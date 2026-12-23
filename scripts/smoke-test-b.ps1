param([string]$Base = "http://127.0.0.1:8080/library")

[Console]::OutputEncoding = [Text.Encoding]::UTF8
$ErrorActionPreference = "Stop"
$script:results = New-Object System.Collections.ArrayList
$run = Get-Date -Format "MMddHHmmss"
$bookTitle = "测试书$run"

function New-Client {
    $h = [System.Net.Http.HttpClientHandler]::new()
    $h.AllowAutoRedirect = $false
    $h.UseCookies = $true
    $h.CookieContainer = [System.Net.CookieContainer]::new()
    return [System.Net.Http.HttpClient]::new($h)
}

function Req($client, $url, $method = "GET", $form = $null) {
    if ($method -eq "POST") {
        $dict = [System.Collections.Generic.Dictionary[string, string]]::new()
        foreach ($k in $form.Keys) { $dict[$k] = [string]$form[$k] }
        $content = [System.Net.Http.FormUrlEncodedContent]::new($dict)
        $resp = $client.PostAsync($url, $content).Result
    } else {
        $resp = $client.GetAsync($url).Result
    }
    $body = $resp.Content.ReadAsStringAsync().Result
    $loc = if ($resp.Headers.Location) { $resp.Headers.Location.ToString() } else { "" }
    return [pscustomobject]@{ Status = [int]$resp.StatusCode; Body = $body; Location = $loc }
}

function Csrf($html) {
    $m = [regex]::Match($html, 'name="csrfToken"\s+value="([^"]+)"')
    if ($m.Success) { return $m.Groups[1].Value }
    return $null
}

function Q($text) { return [uri]::EscapeDataString($text) }

function Note($name, $ok, $detail) {
    [void]$script:results.Add([pscustomobject]@{ 场景 = $name; 结果 = $(if ($ok) { "通过" } else { "失败" }); 详情 = $detail })
    $flag = if ($ok) { "PASS" } else { "FAIL" }
    Write-Host ("[{0}] {1} :: {2}" -f $flag, $name, $detail)
}

# ============ 管理员 ============
$admin = New-Client
$lp = Req $admin "$BASE/login"
$t = Csrf $lp.Body

$r = Req $admin "$BASE/login" "POST" @{ username = "admin"; password = "admin123"; csrfToken = $t }
Note "管理员登录" (($r.Status -eq 302) -and $r.Location -match "/admin/books") "status=$($r.Status) location=$($r.Location)"

$list = Req $admin "$BASE/admin/books"
$has = $true
foreach ($sample in "三体", "活着", "平凡的世界") {
    $samplePage = Req $admin ("$BASE/admin/books?q=" + (Q $sample))
    $has = $has -and $samplePage.Body.Contains("<td>$sample</td>")
}
Note "管理员图书列表含演示样书" (($list.Status -eq 200) -and $has) "status=$($list.Status) 命中3本=$has"
$tok = Csrf $list.Body

$c = Req $admin "$BASE/admin/books/create" "POST" @{ title = "  $bookTitle  "; author = " B组 "; totalCopies = "1"; csrfToken = $tok }
$l2 = Req $admin ("$BASE/admin/books?q=" + (Q $bookTitle))
$m = [regex]::Match($l2.Body, '/admin/books/edit\?bookId=(\d+)')
$newId = if ($m.Success) { $m.Groups[1].Value } else { "" }
$rowOk = $l2.Body.Contains($bookTitle) -and $l2.Body -match ">1<"
Note "新增图书，初始可借=总册数" (($c.Status -eq 302) -and $rowOk) "status=$($c.Status) bookId=$newId 行数据正确=$rowOk"

# ============ 读者 ============
$reader = New-Client
$rlp = Req $reader "$BASE/login"
$rt = Csrf $rlp.Body
$rl = Req $reader "$BASE/login" "POST" @{ username = "reader1"; password = "reader123"; csrfToken = $rt }
Note "读者登录" (($rl.Status -eq 302) -and $rl.Location -match "/books") "status=$($rl.Status) location=$($rl.Location)"

$s = Req $reader ("$BASE/books?q=" + (Q $bookTitle))
Note "读者中文检索命中新书" (($s.Status -eq 200) -and $s.Body.Contains($bookTitle)) "status=$($s.Status)"
$rtok = Csrf $s.Body

$loan = Req $reader "$BASE/loans/borrow" "POST" @{ bookId = $newId; csrfToken = $rtok }
$after = Req $reader ("$BASE/books?q=" + (Q $bookTitle))
Note "借出后库存 1 → 0，按钮变暂无可借" (($loan.Status -eq 302) -and $after.Body.Contains("暂无可借")) "status=$($loan.Status) 暂无可借=$($after.Body.Contains('暂无可借'))"

# ============ 下架 ============
$a2 = Req $admin ("$BASE/admin/books?q=" + (Q $bookTitle))
$aTok = Csrf $a2.Body
$d = Req $admin "$BASE/admin/books/deactivate" "POST" @{ bookId = $newId; csrfToken = $aTok }
$a3 = Req $admin ("$BASE/admin/books?q=" + (Q $bookTitle))
$readerAfter = Req $reader ("$BASE/books?q=" + (Q $bookTitle))
# 检索框会把关键词回显在 value 里，因此用结果行数判断，而不是文本命中
$readerRows = ([regex]::Matches($readerAfter.Body, "<tr>")).Count
Note "下架后读者列表不再展示" (($d.Status -eq 302) -and $a3.Body.Contains("已下架") -and ($readerRows -eq 0)) "status=$($d.Status) 管理员显示已下架=$($a3.Body.Contains('已下架')) 读者结果行数=$readerRows"

$dd = Req $admin "$BASE/admin/books/deactivate" "POST" @{ bookId = $newId; csrfToken = $aTok }
$ad = Req $admin "$BASE/admin/books"
Note "重复下架给友好提示" (($dd.Status -eq 302) -and $ad.Body.Contains("该图书已下架")) "提示出现=$($ad.Body.Contains('该图书已下架'))"

# ============ 归还 ============
$lp2 = Req $admin "$BASE/admin/loans"
$loanRows = [regex]::Matches($lp2.Body, '(?s)<tr>.*?</tr>') |
    Where-Object { $_.Value.Contains("<td>$bookTitle</td>") -and $_.Value.Contains("<td>reader1</td>") }
if (@($loanRows).Count -ne 1) { throw "找不到本批次唯一借阅记录，停止归还" }
$mrec = [regex]::Match($loanRows.Value, 'name="recordId"\s+value="(\d+)"')
if (!$mrec.Success) { throw "本批次借阅记录没有归还入口" }
$recId = $mrec.Groups[1].Value
$ltok = Csrf $lp2.Body
$ret = Req $admin "$BASE/admin/loans/return" "POST" @{ recordId = $recId; csrfToken = $ltok }
$l5 = Req $admin ("$BASE/admin/books?q=" + (Q $bookTitle))
$stockOk = $l5.Body -match "<td>1</td>\s*<td>1</td>"
Note "已下架图书仍可归还，库存 0 → 1" (($ret.Status -eq 302) -and $stockOk) "recordId=$recId status=$($ret.Status) 库存回到1=$stockOk"

# ============ 字面匹配 % _ ! ============
$specials = @(
    @{ title = "百分比%$run"; query = "%$run"; label = "%" },
    @{ title = "下划线_$run"; query = "_$run"; label = "_" },
    @{ title = "感叹!$run"; query = "!$run"; label = "!" }
)
foreach ($sp in $specials) {
    $cur = Req $admin "$BASE/admin/books"
    $tk = Csrf $cur.Body
    $cc = Req $admin "$BASE/admin/books/create" "POST" @{ title = $sp.title; author = "B组"; totalCopies = "1"; csrfToken = $tk }
    $f = Req $admin ("$BASE/admin/books?q=" + (Q $sp.query))
    $rows = ([regex]::Matches($f.Body, "<tr>")).Count - 1
    $hit = $f.Body.Contains($sp.title)
    Note ("字面匹配 " + $sp.label) (($cc.Status -eq 302) -and $hit -and ($rows -eq 1)) "命中行数=$rows"
}

# ============ 边界 ============
$long = Q ("中" * 101)
$tl = Req $reader ("$BASE/books?q=" + $long)
Note "超长关键词返回 400" ($tl.Status -eq 400) "status=$($tl.Status)"

$cur2 = Req $admin "$BASE/admin/books"
$tk2 = Csrf $cur2.Body
$z = Req $admin "$BASE/admin/books/create" "POST" @{ title = "零册书$run"; author = "B组"; totalCopies = "0"; csrfToken = $tk2 }
Note "总册数为 0 返回 400 并回填" (($z.Status -eq 400) -and $z.Body.Contains("总册数必须大于 0")) "status=$($z.Status) 提示=$($z.Body.Contains('总册数必须大于 0'))"

$cur3 = Req $admin "$BASE/admin/books"
$tk3 = Csrf $cur3.Body
$ed = Req $admin "$BASE/admin/books/update" "POST" @{ bookId = $newId; title = $bookTitle; author = "B组"; csrfToken = $tk3 }
$ea = Req $admin "$BASE/admin/books"
Note "原值编辑保存成功" (($ed.Status -eq 302) -and $ea.Body.Contains("图书信息已更新")) "status=$($ed.Status) 提示=$($ea.Body.Contains('图书信息已更新'))"

$nf = Req $admin "$BASE/admin/books/edit?bookId=99999"
Note "编辑不存在的图书返回 404" ($nf.Status -eq 404) "status=$($nf.Status)"

$fb = Req $reader "$BASE/admin/books"
Note "读者访问管理端返回 403" ($fb.Status -eq 403) "status=$($fb.Status)"

$anon = New-Client
$ar = Req $anon "$BASE/books"
Note "未登录访问 /books 跳登录页" (($ar.Status -eq 302) -and $ar.Location -match "/login") "status=$($ar.Status) location=$($ar.Location)"

Write-Host ""
Write-Host "===== 汇总（批次 $run）====="
$script:results | Format-Table -AutoSize | Out-String -Width 220 | Write-Host
$pass = ($script:results | Where-Object { $_.结果 -eq "通过" }).Count
Write-Host ("通过 {0} / {1}" -f $pass, $script:results.Count)
if ($pass -ne $script:results.Count) { throw "存在未通过的图书验收场景" }



# 仅限已导入 01、02 和 src/test/resources/b-counter.sql 的独立演示实例。
param([ValidatePattern('^http://(127\.0\.0\.1|localhost):[0-9]+/library$')][string]$Base = "http://127.0.0.1:8080/library")

[Console]::OutputEncoding = [Text.Encoding]::UTF8
$ErrorActionPreference = "Stop"
$script:results = New-Object System.Collections.ArrayList
$run = Get-Date -Format "MMddHHmmssfff"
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

# 在本批次临时书目上验收真实 multipart 表单，沿用登录会话与 CSRF 校验。
function Submit-BookCover($client, $fields, [byte[]]$bytes) {
    $data = [System.Net.Http.MultipartFormDataContent]::new()
    try {
        foreach ($name in $fields.Keys) {
            $data.Add([System.Net.Http.StringContent]::new([string]$fields[$name]), $name)
        }
        $part = [System.Net.Http.ByteArrayContent]::new($bytes)
        $part.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::new('image/png')
        $data.Add($part, 'cover', 'sample.png')
        $response = $client.PostAsync("$Base/admin/books/update", $data).GetAwaiter().GetResult()
        try { return [int]$response.StatusCode } finally { $response.Dispose() }
    } finally { $data.Dispose() }
}

function Csrf($html) {
    $m = [regex]::Match($html, 'name="csrfToken"\s+value="([^"]+)"')
    if ($m.Success) { return $m.Groups[1].Value }
    return $null
}

function Q($text) { return [uri]::EscapeDataString($text) }

# 在同一个结果行中定位真实书名和操作 ID，避免搜索框回显造成误判。
function Get-BookRow($response, $title) {
    if ($response.Status -ne 200) { throw "检索失败 HTTP $($response.Status)" }
    $cell = '<td>(?:<a class="cover-link" [^>]*><img [^>]*></a>)?' +
        [regex]::Escape([Net.WebUtility]::HtmlEncode($title)) + '<small class="book-details">'
    $rows = @([regex]::Matches($response.Body, '(?s)<tr>.*?</tr>') |
        Where-Object { $_.Value -cmatch $cell })
    if ($rows.Count -ne 1) { throw "书名 $title 应唯一，实际命中 $($rows.Count) 行" }
    return $rows[0].Value
}

function Get-BookId($row) {
    $matchId = [regex]::Match($row, 'name="bookId"\s+value="(\d+)"')
    if (!$matchId.Success) { throw "结果行缺少图书编号" }
    return $matchId.Groups[1].Value
}

function Test-BookStock($row, $id, $total, $available) {
    $cells = [regex]::Matches($row, '<td>(\d+)</td>')
    return (Get-BookId $row) -eq $id -and $cells.Count -eq 2 -and
        $cells[0].Groups[1].Value -eq "$total" -and $cells[1].Groups[1].Value -eq "$available"
}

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
    $has = $has -and [bool](Get-BookRow $samplePage $sample)
}
Note "管理员图书列表含演示样书" (($list.Status -eq 200) -and $has) "status=$($list.Status) 命中3本=$has"
$tok = Csrf $list.Body

$c = Req $admin "$BASE/admin/books/create" "POST" @{ title = "  $bookTitle  "; author = " B组 "; totalCopies = "1"; csrfToken = $tok }
$l2 = Req $admin ("$BASE/admin/books?q=" + (Q $bookTitle))
$newRow = Get-BookRow $l2 $bookTitle
$newId = Get-BookId $newRow
$rowOk = Test-BookStock $newRow $newId 1 1
Note "新增图书，初始可借=总册数" (($c.Status -eq 302) -and $rowOk) "status=$($c.Status) bookId=$newId 行数据正确=$rowOk"

# ============ 读者 ============
$reader = New-Client
$rlp = Req $reader "$BASE/login"
$rt = Csrf $rlp.Body
$rl = Req $reader "$BASE/login" "POST" @{ username = "reader1"; password = "reader123"; csrfToken = $rt }
Note "读者登录" (($rl.Status -eq 302) -and $rl.Location -match "/books") "status=$($rl.Status) location=$($rl.Location)"

$s = Req $reader ("$BASE/books?q=" + (Q $bookTitle))
Note "读者中文检索命中新书" ((Get-BookRow $s $bookTitle).Contains("B组")) "命中本批样书"
$rtok = Csrf $s.Body
$other = New-Client
$otherToken = Csrf (Req $other "$Base/login").Body
$login2 = Req $other "$Base/login" POST @{username='reader2';password='reader123';csrfToken=$otherToken}
if ($login2.Status -ne 302) { throw '第二读者登录失败' }
$sampleUrl = "$Base/books?categoryId=3&q=" + (Q '书单样例')
$mine = Req $reader "$sampleUrl&userId=3"
$theirs = Req $other "$sampleUrl&userId=2"
if (!$mine.Body.Contains('书单样例11')) { throw '请先在独立空库导入 01、02 和 b-counter.sql' }
Note '零库存仍优先显示本人在借和待取' ((Get-BookRow $mine '书单样例11').Contains('我已借阅') -and
    (Get-BookRow $mine '书单样例10').Contains('待领取')) '同页两种状态'
Note '伪造 userId 不改变归属' ((Get-BookRow $theirs '书单样例11').Contains('暂无可借') -and
    (Get-BookRow $theirs '书单样例10').Contains('暂无可借') -and
    (Get-BookRow $theirs '书单样例07').Contains('我已借阅') -and
    (Get-BookRow $mine '书单样例07').Contains('暂无可借')) '切换两账号'
Note '仅显示有效记录和上架书' (!(Get-BookRow $mine '书单样例09').Contains('我已借阅') -and
    !(Get-BookRow $mine '书单样例08').Contains('待领取') -and !$mine.Body.Contains('书单样例12') -and
    !$mine.Body.Contains('/admin/books')) '已还、超时、下架及管理入口'
Note '两端信誉门槛文案和馆内阅览' ($newRow.Contains('信誉分达1分可借阅') -and
    (Get-BookRow $mine '书单样例05').Contains('信誉分达5分可借阅') -and
    (Get-BookRow $mine '书单样例06').Contains('仅馆内阅览')) '1/5/仅馆内'
function Get-StockSnapshot($id) {
    $edit = Req $admin "$BASE/admin/books/edit?bookId=$id"
    $version = [regex]::Match($edit.Body,'name="stockSnapshot" value="([0-9:]+)"').Groups[1].Value
    if (!$version -or !$edit.Body.Contains('name="onsiteCopies"')) {throw '编辑页缺少库存输入或快照'}
    return $version
}
$stock = @{bookId=110; title='书单样例10'; author='乙'; csrfToken=$tok; onsiteCopies=0; stockSnapshot=(Get-StockSnapshot 110)}
$below = Req $admin "$Base/admin/books/update" POST $stock
Note '不能扣减已为读者保留的册数' ($below.Status -eq 400 -and $below.Body.Contains('尚有 1 册待领取')) '已有一册待取'
$stock.bookId=111
$stock.title='书单样例11'
$stock.stockSnapshot=Get-StockSnapshot 111
$stock.onsiteCopies=3
$increase=Req $admin "$Base/admin/books/update" POST $stock
$check=Get-StockSnapshot 111
Note '调整在馆册数保留在借数量' ($increase.Status -eq 302 -and $check -eq '4:3:1:0') '已借出1册，在馆3册'
$stock.title='旧表单不得改名'
$stale=Req $admin "$Base/admin/books/update" POST $stock
Note '旧表单不能覆盖新库存' ($stale.Status -eq 400 -and $stale.Body.Contains('库存已变化') -and
    (Get-BookRow (Req $admin "$Base/admin/books?q=$(Q '书单样例11')") '书单样例11').Contains('乙')) '书名与库存一起保护'
$stock.title='书单样例11'
$stock.onsiteCopies=0
$stock.stockSnapshot=$check
$restore=Req $admin "$Base/admin/books/update" POST $stock
Note '全部借出时在馆数可为零' ($restore.Status -eq 302 -and (Get-StockSnapshot 111) -eq '1:0:1:0') '恢复样例'
$applyCode = Req $reader "$Base/loans/code" POST @{csrfToken=$rtok}
$mine = Req $reader $sampleUrl
$eligible = Get-BookRow $mine '书单样例09'
Note '只核验申请表单，不执行旧版直接借还' ($applyCode.Status -eq 302 -and
    $eligible -match 'action="[^"]*/loans/borrow" method="post"' -and
    ([regex]::Matches($eligible,'name="([^"]+)"') | ForEach-Object { $_.Groups[1].Value }) -join ',' -eq 'csrfToken,bookId' -and
    (Get-BookId $eligible) -eq 109) 'POST 仅两字段'
Note '借阅限制与消息入口' ((Get-BookRow $mine '书单样例05').Contains('信誉分不足') -and
    (Get-BookRow $mine '书单样例06').Contains('仅馆内阅览') -and $mine.Body.Contains('/messages')) '门槛、馆内阅览、消息'
foreach ($n in '11','10','09','03') {
    $title = "书单样例$n"
    $url = "$Base/admin/books?q=" + (Q $title)
    $id = Get-BookId (Get-BookRow (Req $admin $url) $title)
    $attempt = Req $admin "$Base/admin/books/delete" POST @{bookId=$id; csrfToken=$tok}
    $result = Req $admin $url
    Note "拒删样例$n" ($attempt.Status -eq 302 -and $result.Body.Contains('无法删除') -and
        (Get-BookId (Get-BookRow $result $title)) -eq $id) '在借、待取、已还或归档'
}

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

$restoreFields = @{bookId=$newId; csrfToken=$aTok; shelf='off'; q=$bookTitle; page=1}
$restore = Req $admin "$BASE/admin/books/activate" POST $restoreFields
$visible = Req $reader ("$BASE/books?q=" + (Q $bookTitle))
Note '重新上架后恢复读者检索并保留管理筛选' ($restore.Status -eq 302 -and
    $restore.Location.Contains('shelf=off') -and (Get-BookRow $visible $bookTitle).Contains('B组')) '状态与返回条件'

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
    $hit = (Get-BookRow $f $sp.title).Contains("<td>$($sp.title)<small")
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

# 无历史图书的编辑、权限与真正删除
$temporary = "待删图书$run"
$created = Req $admin "$BASE/admin/books/create" POST @{title=$temporary; author='临时作者'; totalCopies=2; csrfToken=$tok}
$tempPage = Req $admin ("$BASE/admin/books?q=" + (Q $temporary))
$tempId = Get-BookId (Get-BookRow $tempPage $temporary)
$editedTitle = "修订图书$run"
$changed = Req $admin "$BASE/admin/books/update" POST @{
    bookId=$tempId; title=$editedTitle; author='修订作者'; totalCopies=999; availableCopies=999; csrfToken=$tok
}
$badEdit = Req $admin "$BASE/admin/books/update" POST @{
    bookId=$tempId; title='　'; author='保留作者'; totalCopies=999; csrfToken=$tok
}
$edited = Req $admin ("$BASE/admin/books?q=" + (Q $editedTitle))
$editedRow = Get-BookRow $edited $editedTitle
Note '编辑忽略伪造库存' ($created.Status -eq 302 -and $changed.Status -eq 302 -and
    $editedRow.Contains('<td>修订作者</td>') -and (Test-BookStock $editedRow $tempId 2 2)) "bookId=$tempId"
Note '空书名回填总册数及输入，清除旧提示' ($badEdit.Status -eq 400 -and
    $badEdit.Body.Contains('书名不能为空') -and $badEdit.Body.Contains('保留作者') -and
    $badEdit.Body -match '总册数[为：]\s*2\s*册' -and !$edited.Body.Contains('图书信息已更新')) "status=$($badEdit.Status)"
$coverFields = @{bookId=$tempId; title=$editedTitle; author='修订作者'; csrfToken=$tok}
$sampleBytes = [IO.File]::ReadAllBytes((Join-Path $PSScriptRoot '../docs/images/b/covers/sample.png'))
$coverUrl = "$BASE/books/cover?bookId=$tempId"
$uploaded = Submit-BookCover $admin $coverFields $sampleBytes
$photo = $reader.GetAsync($coverUrl).GetAwaiter().GetResult()
$jpeg = $photo.Content.ReadAsByteArrayAsync().GetAwaiter().GetResult()
Note '封面上传并向读者返回 JPEG' ($uploaded -eq 302 -and [int]$photo.StatusCode -eq 200 -and
    $photo.Content.Headers.ContentType.MediaType -eq 'image/jpeg' -and $jpeg[0] -eq 255 -and $jpeg[1] -eq 216) "bookId=$tempId"
$photo.Dispose()
$blocked = Submit-BookCover $reader $coverFields $sampleBytes
$coverFields.csrfToken='invalid'
$denied = Submit-BookCover $admin $coverFields $sampleBytes
$coverFields.csrfToken=$tok
Note '拦截读者上传和错误令牌' ($blocked -eq 403 -and $denied -eq 403) "status=$blocked/$denied"
$fake = Submit-BookCover $admin $coverFields ([byte[]](1,2,3))
$tooBig = Submit-BookCover $admin $coverFields ([byte[]]::new(2097153))
$after = $reader.GetByteArrayAsync($coverUrl).GetAwaiter().GetResult()
Note '拒绝伪图片和超限文件并保留原封面' ($fake -eq 400 -and $tooBig -eq 400 -and
    [Convert]::ToBase64String($after) -ceq [Convert]::ToBase64String($jpeg)) "status=$fake/$tooBig"
$withCover = Get-BookRow (Req $admin ("$BASE/admin/books?q=" + (Q $editedTitle))) $editedTitle
Note '上传封面不改变库存' ($withCover.Contains('class="cover-link"') -and
    (Test-BookStock $withCover $tempId 2 2)) "bookId=$tempId"
$removed = Req $admin "$Base/admin/books/update" POST ($coverFields + @{removeCover=1})
$missing = Req $reader $coverUrl
Note '主动移除封面后返回 404' ($removed.Status -eq 302 -and $missing.Status -eq 404) "status=$($missing.Status)"
if ((Submit-BookCover $admin $coverFields $sampleBytes) -ne 302) {throw '重新上传封面失败'}
$deleteUrl = "$BASE/admin/books/delete"
$getDelete = Req $admin ("${deleteUrl}?bookId=$tempId")
$noToken = Req $admin $deleteUrl POST @{bookId=$tempId}
$wrongToken = Req $admin $deleteUrl POST @{bookId=$tempId; csrfToken='invalid'}
$forbidden = Req $reader $deleteUrl POST @{bookId=$tempId; csrfToken=$rtok}
Note 'GET 删除被拒绝' ($getDelete.Status -eq 405) "status=$($getDelete.Status)"
Note '缺失或错误令牌被拒绝' ($noToken.Status -eq 403 -and $wrongToken.Status -eq 403) "status=$($noToken.Status)/$($wrongToken.Status)"
Note '读者越权删除被拒绝' ($forbidden.Status -eq 403) "status=$($forbidden.Status)"
foreach ($badId in '0','-1','abc','9223372036854775808') {
    $invalid = Req $admin $deleteUrl POST @{bookId=$badId; csrfToken=$tok}
    Note "非法编号 $badId" ($invalid.Status -eq 400 -and $invalid.Body.Contains('图书编号')) "status=$($invalid.Status)"
}
$deleted = Req $admin $deleteUrl POST @{bookId=$tempId; csrfToken=$tok}
$goneCover = Req $reader $coverUrl
Note '书目删除后封面失效' ($goneCover.Status -eq 404) "status=$($goneCover.Status)"
$gone = Req $admin ("$BASE/admin/books?q=" + (Q $editedTitle))
$goneReader = Req $reader ("$BASE/books?q=" + (Q $editedTitle))
$repeat = Req $admin $deleteUrl POST @{bookId=$tempId; csrfToken=$tok}
Note '真实删除后两端无结果，再删返回 404' ($deleted.Status -eq 302 -and $repeat.Status -eq 404 -and
    $gone.Body.Contains('图书已删除') -and $gone.Body.Contains('没有符合条件的图书') -and
    $goneReader.Body.Contains('没有符合条件的在架图书')) "bookId=$tempId"
foreach ($number in '-1','1.5','10001','99999999999999999999') {
    $invalid = Req $admin "$BASE/admin/books/create" POST @{
        title="非法册数$run"; author='B组'; totalCopies=$number; csrfToken=$tok
    }
    Note "非法册数 $number" ($invalid.Status -eq 400 -and $invalid.Body.Contains('总册数')) "status=$($invalid.Status)"
}
$absent = Req $admin ("$BASE/admin/books?q=" + (Q "非法册数$run"))
Note '非法样本未入库' ($absent.Body.Contains('没有符合条件的图书')) "status=$($absent.Status)"
foreach ($badPage in '0','-1','abc','1.2','9223372036854775808') {
    $invalid = Req $reader "$BASE/books?page=$badPage"
    Note "非法页码 $badPage" ($invalid.Status -eq 400 -and $invalid.Body.Contains('页码')) "status=$($invalid.Status)"
}
# 创建唯一批次，逐页对比完整书名序列，防止总数正确但跨页重复。
$authorKey = "中文作者$run"
$titleKey = "分页书目$run"
$titles = foreach ($n in 1..12) {
    $title = "$titleKey 第$n 卷"
    $added = Req $admin "$BASE/admin/books/create" POST @{
        title=$title; author=$authorKey; totalCopies=1; csrfToken=$tok
    }
    if ($added.Status -ne 302) { throw "分页样本新增失败 $title" }
    $title
}
$noise = Req $admin "$BASE/admin/books/create" POST @{
    title="干扰项$run"; author='其他作者'; totalCopies=1; csrfToken=$tok
}
if ($noise.Status -ne 302) { throw "干扰项新增失败" }
$allBooks = Req $admin ("$BASE/admin/books?q=" + (Q $authorKey))
$lastId = Get-BookId (Get-BookRow $allBooks $titles[11])
$hidden = Req $admin "$BASE/admin/books/deactivate" POST @{bookId=$lastId; csrfToken=$tok}
if ($hidden.Status -ne 302) { throw "分页样本下架失败" }
foreach ($role in @(
    @{ client=$admin; path='/admin/books'; count=12 },
    @{ client=$reader; path='/books'; count=11 }
)) {
    foreach ($keyword in $authorKey, $titleKey) {
        $url = $Base + $role.path + '?q=' + (Q $keyword)
        $first = Req $role.client $url
        $nextLink = [regex]::Match($first.Body, 'rel="next" href="([^"]+)"')
        if (!$nextLink.Success) { throw "缺少下一页 $url" }
        $nextPath = [Net.WebUtility]::HtmlDecode($nextLink.Groups[1].Value)
        $nextUri = [uri]::new([uri]$Base, $nextPath)
        if ($nextUri.Authority -ne ([uri]$Base).Authority) { throw "翻页地址异常" }
        $second = Req $role.client $nextUri.AbsoluteUri
        $firstTitles = [regex]::Matches($first.Body, '(?s)<tr>\s*<td>([^<]+)<small class="book-details">')
        $secondTitles = [regex]::Matches($second.Body, '(?s)<tr>\s*<td>([^<]+)<small class="book-details">')
        $actual = @($firstTitles + $secondTitles | ForEach-Object { $_.Groups[1].Value })
        $expected = $titles[($role.count - 1)..0]
        $ok = $first.Status -eq 200 -and $second.Status -eq 200 -and
            $firstTitles.Count -eq 10 -and ($actual -join '|') -eq ($expected -join '|') -and
            [Net.WebUtility]::UrlDecode($nextUri.Query).Contains("q=$keyword&") -and
            $second.Body.Contains("共 $($role.count) 本") -and !$second.Body.Contains('rel="next"')
        Note "$($role.path) 条件分页 $keyword" $ok "10+$($secondTitles.Count)"
    }
}
$logout = Req $reader "$BASE/logout" POST @{csrfToken=$rtok}
$again = Req $reader "$BASE/books"
$expired = Req $reader "$BASE/loans/borrow" POST @{bookId=$newId; csrfToken=$rtok}
Note '退出后拦截旧页面和过期表单' ($logout.Status -eq 302 -and $again.Location -match '/login' -and
    $expired.Location -match 'login\?expired=1') "GET=$($again.Status) POST=$($expired.Status)"
$anon = New-Client
$ar = Req $anon "$BASE/books"
Note "未登录访问 /books 跳登录页" (($ar.Status -eq 302) -and $ar.Location -match "/login") "status=$($ar.Status) location=$($ar.Location)"

Write-Host ""
Write-Host "===== 汇总（批次 $run）====="
$script:results | Format-Table -AutoSize | Out-String -Width 220 | Write-Host
$pass = ($script:results | Where-Object { $_.结果 -eq "通过" }).Count
Write-Host ("通过 {0} / {1}" -f $pass, $script:results.Count)
if ($pass -ne $script:results.Count) { throw "存在未通过的图书验收场景" }

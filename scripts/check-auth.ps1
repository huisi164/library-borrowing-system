#requires -Version 7.0
# 仅针对本机演示账号，请先启动 Tomcat。
param(
    [ValidatePattern('^http://(127\.0\.0\.1|localhost):[0-9]+/library$')]
    [string]$Base = 'http://127.0.0.1:8080/library',
    [switch]$WriteDemoData
)
$ErrorActionPreference = 'Stop'
function New-TestSession { New-Object Microsoft.PowerShell.Commands.WebRequestSession }
function Invoke-TestRequest($s, $url, $form=$null) {
    $params=@{Uri=$base+$url; WebSession=$s; SkipHttpErrorCheck=$true; MaximumRedirection=0; NoProxy=$true}
    if($null -ne $form) { $params.Method='Post'; $params.Body=$form }
    Invoke-WebRequest @params -ErrorAction SilentlyContinue
}
function Get-TestToken($response) {
    $value=[regex]::Match($response.Content,'name="csrfToken" value="([^"]+)"').Groups[1].Value
    if($value.Length -lt 32){throw "Missing token, status $($response.StatusCode)"}
    $value
}
function Confirm-Response($res, $code, $location='', $contains=''){
    if($res.StatusCode -ne $code -or ($location -and !([string]$res.Headers.Location).EndsWith("/library$location")) -or ($contains -and !$res.Content.Contains($contains))){
        throw "Expected $code $location $contains, got $($res.StatusCode) $($res.Headers.Location)"
    }
    Write-Host "PASS $code $location $contains"
}

$anon=New-TestSession
Confirm-Response (Invoke-TestRequest $anon '/') 302 '/login'
Confirm-Response (Invoke-TestRequest $anon '/assets/css/style.css') 200
Confirm-Response (Invoke-TestRequest $anon '/admin/books') 302 '/login'
Confirm-Response (Invoke-TestRequest $anon '/loans/borrow' @{bookId=1}) 302 '/login?expired=1'
Confirm-Response (Invoke-TestRequest (New-TestSession) '/login' @{username='admin'}) 302 '/login?expired=1'
$token=Get-TestToken (Invoke-TestRequest $anon '/login')
Confirm-Response (Invoke-TestRequest $anon '/login' @{username='admin'}) 403 '' '没有访问权限'
Confirm-Response (Invoke-TestRequest $anon '/login' @{csrfToken='bad'}) 403
foreach ($name in 'reader1','missing') {
    $bad=Invoke-TestRequest $anon '/login' @{username=$name;password='incorrect';csrfToken=$token}
    Confirm-Response $bad 200 '' '用户名或密码错误'
    if($bad.Content.Contains('incorrect')){throw 'Reflected password'}
}
foreach($name in 'reader1','reader2','admin') {
    $s=New-TestSession
    $admin=$name -eq 'admin'
    $pwdText=if($admin){'admin123'}else{'reader123'}
    $path=if($admin){'/admin/books'}else{'/books'}
    $role=if($admin){'图书管理'}else{'查找图书'}
    $denied=if($admin){'/loans'}else{'/admin/books'}
    $write=if($admin){'/admin/books/create'}else{'/loans/borrow'}
    $token=Get-TestToken (Invoke-TestRequest $s '/login')
    $id=$s.Cookies.GetCookies("$base/login")['JSESSIONID'].Value
    Confirm-Response (Invoke-TestRequest $s '/login' @{username=$name;password=$pwdText;csrfToken=$token}) 302 $path
    $newid=$s.Cookies.GetCookies("$base/login")['JSESSIONID'].Value
    if(!$id -or !$newid -or $id -eq $newid){throw "Session ID not rotated"}
    $page=Invoke-TestRequest $s $path
    Confirm-Response $page 200 '' $role
    $next=Get-TestToken $page
    if($next -eq $token){throw "Token not rotated"}
    Write-Host "PASS $name session + token rotation"
    Confirm-Response (Invoke-TestRequest $s '/login') 302 $path
    Confirm-Response (Invoke-TestRequest $s $denied) 403 '' '没有访问权限'
    Confirm-Response (Invoke-TestRequest $s $write @{bookId=1}) 403
    Confirm-Response (Invoke-TestRequest $s $write @{csrfToken='wrong'}) 403
    Confirm-Response (Invoke-TestRequest $s '/missing-page') 404 '' '找不到这个页面'
    Confirm-Response (Invoke-TestRequest $s '/logout') 405 '' '当前请求方式不受支持'
    Confirm-Response (Invoke-TestRequest $s '/logout' @{csrfToken=$token}) 403
    Confirm-Response (Invoke-TestRequest $s $path) 200 '' $role
    Confirm-Response (Invoke-TestRequest $s '/logout' @{csrfToken=$next}) 302 '/login'
    Confirm-Response (Invoke-TestRequest $s $path) 302 '/login'
}

Confirm-Response (Invoke-TestRequest $anon '/admin/users') 302 '/login'
Confirm-Response (Invoke-TestRequest $anon '/register/other') 302 '/login'
$reg=Invoke-TestRequest $anon '/register'
Confirm-Response $reg 200 '' '注册读者账号'
$token=Get-TestToken $reg
Confirm-Response (Invoke-TestRequest $anon '/register' @{csrfToken='wrong'}) 403
Confirm-Response (Invoke-TestRequest (New-TestSession) '/register' @{}) 302 '/login?expired=1'
if(!$WriteDemoData){return}

# 仅在可丢弃的本地演示实例显式开启。只清理本次生成的账号。
function Start-TestLogin($name,$password,$path) {
    $session=New-TestSession
    $csrf=Get-TestToken (Invoke-TestRequest $session '/login')
    $loginResult=Invoke-TestRequest $session '/login' @{username=$name;password=$password;csrfToken=$csrf}
    Confirm-Response $loginResult 302 $path
    return $session
}
function Get-RowCount($response) { return [regex]::Matches($response.Content,'data-reader-id=').Count }
function Get-ReaderId($response,$name) {
    $pattern='(?s)<tr data-reader-id="(\d+)">\s*<td>[^<]*<input [^>]+>\s*\1</td>\s*<td class="reader-name"><span class="account-name">'+[regex]::Escape($name)+'</span>'
    $idMatch=[regex]::Match($response.Content,$pattern)
    if(!$idMatch.Success){throw "缺少目标读者 $name"}
    return $idMatch.Groups[1].Value
}
$prefix='联调_!%'+[guid]::NewGuid().ToString('N').Substring(0,9)
$user=$prefix+'a'
$pw='Test-'+[guid]::NewGuid().ToString('N')
$register=@{username="  $user  ";password=$pw;confirmPassword=$pw;csrfToken=$token;role='ADMIN'}
foreach($invalid in @(@{username='　'},@{username=('中'*51)},@{password='      　 '},@{password='short'},@{confirmPassword='different'})){
    $form=$register.Clone()
    foreach($key in $invalid.Keys){$form[$key]=$invalid[$key]}
    $res=Invoke-TestRequest $anon '/register' $form
    Confirm-Response $res 400 '' 'role="alert"'
    if($res.Content.Contains($pw)){throw '密码回显'}
}
Confirm-Response (Invoke-TestRequest $anon '/register' $register) 302 '/login'
Confirm-Response (Invoke-TestRequest $anon '/login') 200 '' '注册成功'
$register.username=$user.ToUpperInvariant()
Confirm-Response (Invoke-TestRequest $anon '/register' $register) 400 '' '用户名已被使用'
$reader=Start-TestLogin $user $pw '/books'
$readerPage=Invoke-TestRequest $reader '/books'
$readerToken=Get-TestToken $readerPage
if($readerPage.Content.Contains('/admin/users')){throw '读者菜单出现管理入口'}
Confirm-Response (Invoke-TestRequest $reader '/admin/users') 403
Confirm-Response (Invoke-TestRequest $reader '/admin/users/delete' @{userId=1;csrfToken=$readerToken}) 403
$mgr=Start-TestLogin 'admin' 'admin123' '/admin/books'
$list=Invoke-TestRequest $mgr '/admin/users'
Confirm-Response $list 200 '' '读者管理'
$mt=Get-TestToken $list
if($list.Content.Contains('pbkdf2_sha256')){throw '列表不应包含密码哈希'}
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/create' @{csrfToken=$mt;username='　';password=$pw;confirmPassword=$pw}) 400 '' '用户名须为'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users?q=admin') 200 '' '没有找到读者'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/new') 200 '' '确认密码'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/delete') 405
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/delete' @{userId=2;csrfToken='bad'}) 403
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/update' @{userId=1;username='blocked';csrfToken=$mt}) 404
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/edit?userId=0') 400 '' '读者编号'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/edit?userId=999999999') 404
foreach($badPage in '0','-1','1a','','999999999999999999999'){
    Confirm-Response (Invoke-TestRequest $mgr "/admin/users?page=$badPage") 400 '' '页码'
}
foreach($n in 1..11){
    $new=@{username="$prefix$n";password=$pw;confirmPassword=$pw;csrfToken=$mt;role='ADMIN'}
    Confirm-Response (Invoke-TestRequest $mgr '/admin/users/create' $new) 302 '/admin/users'
}
$search='/admin/users?q='+[uri]::EscapeDataString($prefix)
$first=Invoke-TestRequest $mgr $search
Confirm-Response $first 200 '' '共 12 位读者 · 第 1 / 2 页'
$link=[regex]::Match($first.Content,'rel="next" href="([^"]+)"').Groups[1].Value
if(!$link.StartsWith('/library/admin/users?')){throw '缺少下一页链接'}
$second=Invoke-TestRequest $mgr ([Net.WebUtility]::HtmlDecode($link).Substring(8))
Confirm-Response $second 200 '' '共 12 位读者 · 第 2 / 2 页'
if((Get-RowCount $first) -ne 10 -or (Get-RowCount $second) -ne 2){throw '分页数量错误'}
$id=Get-ReaderId $second $user
Confirm-Response (Invoke-TestRequest $mgr "/admin/users/edit?userId=$id") 200 '' $user
$edit=@{userId=$id;username=$user;csrfToken=$mt}
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/update' $edit) 302 '/admin/users'
$edit.username='admin'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/update' $edit) 400 '' '用户名已被使用'
$edit.username=$user+'新'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/update' $edit) 302 '/admin/users'
Confirm-Response (Invoke-TestRequest $reader '/books') 200 '' $edit.username
$renamedSession=Start-TestLogin $edit.username $pw '/books'
$renamed=Invoke-TestRequest $mgr "$search&page=999"
if((Get-ReaderId $renamed $edit.username) -ne $id){throw '修改后编号错误'}
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/delete' @{userId=$id;csrfToken=$mt}) 302 '/admin/users'
Confirm-Response (Invoke-TestRequest $reader '/loans/borrow' @{bookId=1;csrfToken=$readerToken}) 302 '/login?expired=1'
Confirm-Response (Invoke-TestRequest $reader '/books') 302 '/login'
Confirm-Response (Invoke-TestRequest $renamedSession '/books') 302 '/login'
Confirm-Response (Invoke-TestRequest $mgr $search) 200 '' '共 11 位读者'
# 原始种子中的管理员受保护。借阅外键保护另用专用数据在隔离实例验证。
Confirm-Response (Invoke-TestRequest $mgr '/admin/users/delete' @{userId=1;csrfToken=$mt}) 302 '/admin/users'
Confirm-Response (Invoke-TestRequest $mgr '/admin/users') 200 '' '不能删除当前登录账号'
foreach($n in 1..11){
    $sample=Invoke-TestRequest $mgr ($search+$n)
    $sampleId=Get-ReaderId $sample "$prefix$n"
    Confirm-Response (Invoke-TestRequest $mgr '/admin/users/delete' @{userId=$sampleId;csrfToken=$mt}) 302 '/admin/users'
}
Confirm-Response (Invoke-TestRequest $mgr $search) 200 '' '没有找到读者'
Write-Host 'PASS 注册与读者管理，分页 10+2，删除后剩 11，本批次临时读者已清理'

#requires -Version 7.0
# 仅针对本机演示账号，请先启动 Tomcat。
$ErrorActionPreference = 'Stop'
$base = 'http://127.0.0.1:8080/library'
function New-TestSession { New-Object Microsoft.PowerShell.Commands.WebRequestSession }
function Invoke-TestRequest($s, $url, $form=$null) {
    $params=@{Uri=$base+$url; WebSession=$s; SkipHttpErrorCheck=$true; MaximumRedirection=0}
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

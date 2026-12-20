#requires -Version 7.0
# 默认仅下载和预检。在独立演示库加 -WriteDemoData 可确认入库，会保留三本示例书。
param(
    [ValidatePattern('^http://(127\.0\.0\.1|localhost):[0-9]+/library$')]
    [string]$Base = 'http://127.0.0.1:8080/library',
    [switch]$WriteDemoData
)
$ErrorActionPreference = 'Stop'
$admin = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
$reader = [Microsoft.PowerShell.Commands.WebRequestSession]::new()
$path = '/admin/books'
function Invoke-BookRequest($Session, $Route, $Fields = $null, [switch]$Upload) {
    $options = @{
        Uri = $Base + $Route
        WebSession = $Session
        NoProxy = $true
        SkipHttpErrorCheck = $true
        MaximumRedirection = 0
    }
    if ($null -ne $Fields) {
        $options.Method = 'POST'
        if ($Upload) { $options.Form = $Fields } else { $options.Body = $Fields }
    }
    Invoke-WebRequest @options -ErrorAction SilentlyContinue
}
function Assert-BookCheck($Ok, $Note) {
    if (!$Ok) { throw "FAIL $Note" }
    Write-Host "PASS $Note"
}
function Get-BookField($Response, $Name) {
    $value = [regex]::Match($Response.Content, ('name="' + $Name + '" value="([^"]+)"')).Groups[1].Value
    if (!$value) { throw "未找到 $Name" }
    $value
}
function Start-BookSession($Session, $Name, $Password) {
    $csrf = Get-BookField (Invoke-BookRequest $Session '/login') 'csrfToken'
    $login = Invoke-BookRequest $Session '/login' @{username=$Name;password=$Password;csrfToken=$csrf}
    Assert-BookCheck ($login.StatusCode -eq 302) "$Name 登录"
}
Start-BookSession $admin 'admin' 'admin123'
Start-BookSession $reader 'reader1' 'reader123'
foreach ($route in 'export','import','template') {
    $response = Invoke-BookRequest $reader "$path/$route"
    Assert-BookCheck ($response.StatusCode -eq 403) "读者无法访问 $route"
}
$csrf = Get-BookField (Invoke-BookRequest $admin "$path/import") 'csrfToken'
$demo = Join-Path ([IO.Path]::GetTempPath()) ("books-" + [guid]::NewGuid().ToString('N') + '.xlsx')
try {
    foreach ($route in 'template', 'export', 'template?example=1') {
        $response = Invoke-BookRequest $admin "$path/$route"
        Assert-BookCheck ($response.StatusCode -eq 200 -and $response.Content[0] -eq 80 -and
            $response.Content[1] -eq 75 -and $response.Headers.'Content-Disposition' -match 'attachment') "下载 $route"
    }
    [IO.File]::WriteAllBytes($demo, $response.Content)
    $upload = @{action='preview';file=(Get-Item -LiteralPath $demo);csrfToken='invalid'}
    $invalid = Invoke-BookRequest $admin "$path/import" $upload -Upload
    Assert-BookCheck ($invalid.StatusCode -eq 403) '预检拒绝错误令牌'
    $upload.csrfToken = $csrf
    $preview = Invoke-BookRequest $admin "$path/import" $upload -Upload
    Assert-BookCheck ($preview.StatusCode -eq 200 -and $preview.Content.Contains('共 3 条') -and
        $preview.Content.Contains('错误 0 条')) '三条示例数据预检'
    if ($WriteDemoData) {
        if (!$preview.Content.Contains('待新增 3 种')) { throw '已有示例书目，请在全新独立演示库执行写入验收。' }
        $fields = @{action='confirm';previewToken=(Get-BookField $preview 'previewToken');csrfToken=$csrf}
        $result = Invoke-BookRequest $admin "$path/import" $fields
        $list = Invoke-BookRequest $admin $path
        Assert-BookCheck ($result.StatusCode -eq 302 -and $list.Content.Contains('已导入 3 种图书，共 6 册')) '新增三种六册'
        $again = Invoke-BookRequest $admin "$path/import" $fields
        Assert-BookCheck ($again.StatusCode -eq 400) '拒绝重复确认'
        $duplicates = Invoke-BookRequest $admin "$path/import" $upload -Upload
        Assert-BookCheck ($duplicates.Content.Contains('跳过 3 条') -and
            !$duplicates.Content.Contains('value="confirm"')) '重复导入全部跳过'
    } elseif ($preview.Content.Contains('name="previewToken"')) {
        $cancel = Invoke-BookRequest $admin "$path/import" @{
            action='cancel';previewToken=(Get-BookField $preview 'previewToken');csrfToken=$csrf
        }
        Assert-BookCheck ($cancel.StatusCode -eq 302) '取消预览'
    }
} finally {
    if (Test-Path -LiteralPath $demo) { Remove-Item -LiteralPath $demo }
}

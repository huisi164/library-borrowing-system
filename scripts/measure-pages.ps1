#requires -Version 7.0
# 仅用于本机 01 + 02 初始化的独立演示库。读者访问页面时会触发到期检查。
param(
    [ValidatePattern('^http://127\.0\.0\.1:[0-9]{1,5}/library$')]
    [string]$Base = 'http://127.0.0.1:8080/library',
    [ValidateRange(1, 10000)]
    [int]$Samples = 100
)
$ErrorActionPreference = 'Stop'

foreach ($path in '/books', '/loans', '/admin/books') {
    $handler = [System.Net.Http.HttpClientHandler]::new()
    $handler.AllowAutoRedirect = $false
    $handler.UseProxy = $false
    $client = [System.Net.Http.HttpClient]::new($handler)
    try {
        $login = $client.GetStringAsync("$Base/login").GetAwaiter().GetResult()
        $token = [regex]::Match($login, 'name="csrfToken"\s+value="([^"]+)"').Groups[1].Value
        if (!$token) { throw 'Missing login token' }
        $form = [Collections.Generic.Dictionary[string,string]]::new()
        $form['csrfToken'] = $token
        $admin = $path -eq '/admin/books'
        $form['username'] = if ($admin) { 'admin' } else { 'reader1' }
        $form['password'] = if ($admin) { 'admin123' } else { 'reader123' }
        $body = [System.Net.Http.FormUrlEncodedContent]::new($form)
        $response = $client.PostAsync("$Base/login", $body).GetAwaiter().GetResult()
        $status = [int]$response.StatusCode
        $response.Dispose()
        $body.Dispose()
        if ($status -ne 302) { throw "Demo login failed ($status)" }

        $expected = if ($path -eq '/loans') { '平凡的世界' } else { '三体' }
        $timer = [Diagnostics.Stopwatch]::new()
        $times = for ($i = -20; $i -lt $Samples; $i++) {
            $timer.Restart()
            $html = $client.GetStringAsync("$Base$path").GetAwaiter().GetResult()
            $timer.Stop()
            if (!$html.Contains($expected)) { throw "Missing demo book on $path" }
            if ($i -ge 0) { $timer.Elapsed.TotalMilliseconds }
        }
        $sorted = @($times | Sort-Object)
        $median = ($sorted[[math]::Floor(($Samples-1)/2)] + $sorted[[math]::Floor($Samples/2)]) / 2
        [pscustomobject]@{
            Path = $path
            Samples = $Samples
            MedianMs = [math]::Round($median, 3)
            P95Ms = [math]::Round($sorted[[math]::Ceiling($Samples*0.95)-1], 3)
        }
    } finally {
        $client.Dispose()
    }
}

param(
    [string]$tagName = "v1.8.8",
    [string]$releaseTitle = "ChordPlay v1.8.8",
    [string]$ExpectedCertSha256 = $env:ANDROID_CERT_SHA256
)

[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$credInput = @("protocol=https", "host=github.com", "")
$token = ($credInput | git credential fill | Select-String "password=(.*)").Matches.Groups[1].Value
if (-not $token) {
    Write-Error "Could not retrieve GitHub token from git credentials."
    exit 1
}

$repoOwner = "code4nigel"
$repoName = "ChordPlay"
$notesPath = Join-Path $PSScriptRoot "..\app\version\RELEASE_NOTES.md"
$fullNotes = if (Test-Path $notesPath) { [System.IO.File]::ReadAllText($notesPath) } else { "ChordPlay $tagName release" }
$releaseNotes = if ($fullNotes -match '(?s)(# ChordPlay v1\.8\.8.*?)(?=\r?\n---\r?\n# ChordPlay|\Z)') {
    $matches[1].Trim()
} else {
    $fullNotes
}

$headers = @{
    "Authorization" = "Bearer $token"
    "Accept"        = "application/vnd.github+json"
    "User-Agent"    = "ChordPlay-Release-Script"
}

# 1. Check if release already exists
$release = $null
try {
    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$repoOwner/$repoName/releases/tags/$tagName" -Headers $headers -Method Get
    Write-Host "Found existing release for $tagName (ID: $($release.id))"
} catch {
    Write-Host "No release exists yet for tag $tagName. Creating new release..."
}

if (-not $release) {
    $createBody = @{
        tag_name         = $tagName
        target_commitish = "main"
        name             = $releaseTitle
        body             = $releaseNotes
        draft            = $false
        prerelease       = $false
    } | ConvertTo-Json

    $release = Invoke-RestMethod -Uri "https://api.github.com/repos/$repoOwner/$repoName/releases" -Headers $headers -Method Post -Body $createBody
    Write-Host "Created release $tagName with ID $($release.id)"
}

Write-Host "Release HTML URL: $($release.html_url)"
Write-Host "Upload URL: $($release.upload_url)"

# 2. Verify APK signing certificates (optional SHA-256 check via -ExpectedCertSha256 or $env:ANDROID_CERT_SHA256)
Write-Host "Verifying APK signing certificates..." -ForegroundColor Cyan

$apkFiles = @(
    (Join-Path $PSScriptRoot "..\app\version\chordplay-v1.8.8-build34-devDebug-universal.apk"),
    (Join-Path $PSScriptRoot "..\app\version\chordplay-v1.8.8-build34-devDebug-arm64.apk"),
    (Join-Path $PSScriptRoot "..\app\version\chordplay-v1.8.8-build34-devDebug.apk")
)

$sdkCandidates = @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT) | Where-Object { $_ }
if ($env:LOCALAPPDATA) {
    $sdkCandidates += (Join-Path $env:LOCALAPPDATA "Android\Sdk")
}
$apksigner = $null
foreach ($sdkRoot in $sdkCandidates) {
    $buildToolsDir = Join-Path $sdkRoot "build-tools"
    if (Test-Path $buildToolsDir) {
        $found = Get-ChildItem -Path $buildToolsDir -Directory |
            Sort-Object Name -Descending |
            ForEach-Object { Join-Path $_.FullName "apksigner.bat" } |
            Where-Object { Test-Path $_ } |
            Select-Object -First 1
        if ($found) {
            $apksigner = $found
            break
        }
    }
}

$normalizedExpectedSha256 = ($ExpectedCertSha256 -replace '[:\s-]', '').ToLowerInvariant()
if (-not $normalizedExpectedSha256) {
    Write-Host "No -ExpectedCertSha256 or ANDROID_CERT_SHA256 configured; verifying APK signatures without pinned fingerprint matching." -ForegroundColor Yellow
}

foreach ($apkPath in $apkFiles) {
    if (-not (Test-Path $apkPath)) {
        Write-Warning "File not found: $apkPath"
        continue
    }
    $apkFileName = [System.IO.Path]::GetFileName($apkPath)
    if ($apksigner) {
        $sigOutput = & $apksigner verify --print-certs "$apkPath" 2>&1 | Out-String
        if ($LASTEXITCODE -ne 0) {
            Write-Warning "APK $apkFileName failed apksigner signature verification."
        } elseif ($normalizedExpectedSha256) {
            $normalizedSig = ($sigOutput -replace '[:\s]', '').ToLowerInvariant()
            if ($normalizedSig.Contains($normalizedExpectedSha256)) {
                Write-Host "Verified ${apkFileName}: Signing certificate matches expected SHA-256." -ForegroundColor Green
            } else {
                Write-Warning "APK $apkFileName signing certificate does not match expected SHA-256 ($ExpectedCertSha256)."
            }
        } else {
            Write-Host "Verified ${apkFileName}: Valid APK signature." -ForegroundColor Green
        }
    } else {
        Write-Host "apksigner tool not located; skipping signature verification for $apkFileName."
    }
}

# 3. Upload APK files from app/version

$uploadBase = $release.upload_url -replace '\{\?name,label\}', ''

Add-Type -AssemblyName System.Net.Http
$httpClient = [System.Net.Http.HttpClient]::new()
$httpClient.DefaultRequestHeaders.Authorization = [System.Net.Http.Headers.AuthenticationHeaderValue]::new("Bearer", $token)
$httpClient.DefaultRequestHeaders.Add("Accept", "application/vnd.github+json")
$httpClient.DefaultRequestHeaders.Add("User-Agent", "ChordPlay-Release-Script")
$httpClient.Timeout = [TimeSpan]::FromMinutes(15)

foreach ($apkPath in $apkFiles) {
    if (-not (Test-Path $apkPath)) {
        Write-Warning "File not found: $apkPath"
        continue
    }

    $fileName = [System.IO.Path]::GetFileName($apkPath)
    $fileInfo = Get-Item $apkPath
    $fileSizeMB = [Math]::Round($fileInfo.Length / 1MB, 2)
    Write-Host "Preparing to upload $fileName ($fileSizeMB MB)..."

    # Check if asset already exists in the release
    $currentRelease = Invoke-RestMethod -Uri "https://api.github.com/repos/$repoOwner/$repoName/releases/$($release.id)" -Headers $headers
    $existingAsset = $currentRelease.assets | Where-Object { $_.name -eq $fileName }
    if ($existingAsset) {
        Write-Host "Asset $fileName already exists (ID: $($existingAsset.id)). Deleting previous asset first..."
        $deleteUrl = "https://api.github.com/repos/$repoOwner/$repoName/releases/assets/$($existingAsset.id)"
        Invoke-RestMethod -Uri $deleteUrl -Headers $headers -Method Delete
        Start-Sleep -Seconds 2
    }

    $uploadUrl = "$uploadBase`?name=$fileName"
    Write-Host "Uploading to: $uploadUrl"

    $fileStream = [System.IO.File]::OpenRead($apkPath)
    try {
        $streamContent = [System.Net.Http.StreamContent]::new($fileStream)
        $streamContent.Headers.ContentType = [System.Net.Http.Headers.MediaTypeHeaderValue]::Parse("application/vnd.android.package-archive")

        $response = $httpClient.PostAsync($uploadUrl, $streamContent).Result
        if ($response.IsSuccessStatusCode) {
            Write-Host "Successfully uploaded $fileName!"
        } else {
            $errText = $response.Content.ReadAsStringAsync().Result
            Write-Error "Failed to upload $fileName. Status: $($response.StatusCode) - $errText"
        }
    } finally {
        $fileStream.Dispose()
    }
}

$httpClient.Dispose()
Write-Host "All assets processed for release $tagName."

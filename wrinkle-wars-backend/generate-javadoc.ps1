[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
$app = $PSScriptRoot
$id = [Guid]::NewGuid().ToString('N').Substring(0,12)
$work = Join-Path ([IO.Path]::GetTempPath()) "ww-javadoc-$id"
$target = Join-Path $app 'target'
$dest = Join-Path $target 'javadoc'
$staged = Join-Path $target "javadoc-staging-$id"
$backup = Join-Path $target "javadoc-previous-$id"
$log = Join-Path $target 'javadoc-maven.log'
$goal = 'org.apache.maven.plugins:maven-javadoc-plugin:3.11.2:javadoc'
$argsMaven = @('-B','-DskipTests','-Dshow=private','-Ddoclint=all,-missing','-Dencoding=UTF-8','-Ddocencoding=UTF-8','-Dcharset=UTF-8','-Dlocale=en',$goal)
try {
    & docker info --format '{{.ServerVersion}}'
    if ($LASTEXITCODE -ne 0) { throw 'Docker Desktop is not ready.' }
    New-Item -ItemType Directory -Path (Join-Path $work 'src') -Force | Out-Null
    New-Item -ItemType Directory -Path $target -Force | Out-Null
    Copy-Item -LiteralPath (Join-Path $app 'pom.xml') -Destination $work
    Copy-Item -LiteralPath (Join-Path $app 'src/main') -Destination (Join-Path $work 'src') -Recurse
    # No test sources, database or staff credentials enter this isolated build.
    $previousPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = 'Continue'
        & docker run --rm --mount "type=bind,source=$work,target=/workspace" -v 'ww-maven-cache:/root/.m2' -w /workspace 'maven:3.9-eclipse-temurin-21' mvn @argsMaven 2>&1 | ForEach-Object { $_.ToString() } | Tee-Object -FilePath $log
        $mavenExit = $LASTEXITCODE
    } finally { $ErrorActionPreference = $previousPreference }
    if ($mavenExit -ne 0) { throw "Maven JavaDoc failed (exit $mavenExit). See $log" }
    $candidates = @(Get-ChildItem -LiteralPath (Join-Path $work 'target') -Recurse -Filter 'allclasses-index.html' -File | Where-Object { Test-Path -LiteralPath (Join-Path $_.DirectoryName 'index.html') })
    if ($candidates.Count -ne 1) { throw "Expected one JavaDoc output directory; found $($candidates.Count)" }
    $output = $candidates[0].DirectoryName
    $index = [IO.File]::ReadAllText((Join-Path $output 'allclasses-index.html'))
    $classes = @('com/wrinklewars/engine/BaseGameEngine.html','com/wrinklewars/services/MaintenanceService.html','com/wrinklewars/services/NotificationService.html','com/wrinklewars/controllers/NotificationController.html','com/wrinklewars/controllers/PasswordResetController.html','com/wrinklewars/dto/ChallengeResponse.html','com/wrinklewars/entities/Notification.html')
    foreach ($rel in @('index.html','allclasses-index.html','allpackages-index.html','type-search-index.js','member-search-index.js') + $classes) {
        if (-not (Test-Path -LiteralPath (Join-Path $output $rel) -PathType Leaf)) { throw "JavaDoc output incomplete: $rel" }
    }
    foreach ($rel in $classes) {
        if (-not $index.Contains($rel)) { throw "Missing class link in index: $rel" }
    }
    $search = @(Get-ChildItem -LiteralPath $output -Recurse -Filter 'search.js' -File)
    if ($search.Count -lt 1) { throw 'JavaDoc search script missing.' }
    $typeIndex = [IO.File]::ReadAllText((Join-Path $output 'type-search-index.js'))
    foreach ($name in @('BaseGameEngine','NotificationService','PasswordResetController','ChallengeResponse')) {
        if (-not $typeIndex.Contains($name)) { throw "Missing type search entry: $name" }
    }
    # Install only validated generated output; preserve earlier output if replacement fails.
    Copy-Item -LiteralPath $output -Destination $staged -Recurse
    if (Test-Path -LiteralPath $dest) { Move-Item -LiteralPath $dest -Destination $backup }
    try { Move-Item -LiteralPath $staged -Destination $dest }
    catch {
        if ((Test-Path -LiteralPath $backup) -and -not (Test-Path -LiteralPath $dest)) { Move-Item -LiteralPath $backup -Destination $dest }
        throw
    }
    if (Test-Path -LiteralPath $backup) { Remove-Item -LiteralPath $backup -Recurse -Force }
    $warnings = @(Select-String -LiteralPath $log -Pattern '(?i)\[WARNING\]|\bwarning:')
    Write-Host "JAVADOC MAVEN: SUCCESS - index, 7 class links and search assets verified; warning lines=$($warnings.Count)" -ForegroundColor Green
    Write-Host "JAVADOC HTML: $(Join-Path $dest 'index.html')"
    Write-Host "JAVADOC LOG: $log"
} finally {
    if (Test-Path -LiteralPath $work) { Remove-Item -LiteralPath $work -Recurse -Force }
    if (Test-Path -LiteralPath $staged) { Remove-Item -LiteralPath $staged -Recurse -Force }
}

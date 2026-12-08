[CmdletBinding()]
param()
$ErrorActionPreference='Stop'
Set-StrictMode -Version Latest
function Run([string]$Command,[string[]]$Arguments) { & $Command @Arguments; if($LASTEXITCODE -ne 0){throw "$Command failed ($LASTEXITCODE)"} }
# All services use unique names and a disposable Docker network.
$app=$PSScriptRoot
$suffix=[Guid]::NewGuid().ToString('N').Substring(0,10)
$network="ww-v830-load-$suffix"
$db="$network-db"
$backend="$network-backend"
$image="ww-v830-load:$suffix"
$staff=Join-Path ([System.IO.Path]::GetTempPath()) "$network-staff.txt"
$password=[Guid]::NewGuid().ToString('N')
$report=Join-Path ([System.IO.Path]::GetTempPath()) "$network-backend.log"
$state=Join-Path ([System.IO.Path]::GetTempPath()) "$network-remember-state"
$netCreated=$false; $dbCreated=$false; $backendCreated=$false; $imageCreated=$false
try {
    # Synthetic test-only accounts, never the game's staff file.
    $lines=foreach($role in @('OWNER','ADMIN','DEVELOPER')) { "${role}_EMAIL=$($role.ToLowerInvariant())@example.org"; "${role}_PASSWORD=$([Guid]::NewGuid().ToString('N'))A1" }
    $lines | Set-Content -Encoding ASCII -LiteralPath $staff
    Run 'docker' @('network','create',$network); $netCreated=$true
    Run 'docker' @('run','--rm','-d','--name',$db,'--network',$network,'--network-alias','db','-e','POSTGRES_DB=wrinklewars','-e','POSTGRES_USER=postgres','-e',"POSTGRES_PASSWORD=$password",'postgres:17'); $dbCreated=$true
    $ready=$false
    for($i=0;$i -lt 60;$i++){ & docker exec $db pg_isready -U postgres -d wrinklewars; if($LASTEXITCODE -eq 0){$ready=$true;break}; Start-Sleep -Seconds 2 }
    if(-not $ready){throw 'Disposable database not ready'}
    Run 'docker' @('build','-t',$image,$app);$imageCreated=$true
    Run 'docker' @('run','-d','--name',$backend,'--network',$network,'--network-alias','backend','-e',"SPRING_DATASOURCE_PASSWORD=$password",'-v',"${staff}:/app/STAFF-CREDENTIALS.txt:ro",$image);$backendCreated=$true
    # No ports exposed to the host; no live game database or credentials used.
    Run 'docker' @('run','--rm','--network',$network,'-v',"${app}/src/test/load:/load:ro",'node:22-alpine','node','/load/load-v830.mjs')
    # Real process restart on the same disposable database; never log the synthetic bearer.
    New-Item -ItemType Directory -Path $state | Out-Null
    Run 'docker' @('run','--rm','--network',$network,'-v',"${app}/src/test/load:/load:ro",'-v',"${state}:/state",'node:22-alpine','node','/load/remember-restart.mjs','before')
    # Read only the synthetic account ID, never its stored cookie. Compare physical attendance rows.
    $fixtureId=[int]((Get-Content -LiteralPath (Join-Path $state 'remember-fixture.json') -Raw | ConvertFrom-Json).id)
    if($fixtureId -le 0){throw 'Invalid synthetic account ID'}
    $attendanceSql="SELECT id::text || ':' || access_date::text FROM user_daily_access WHERE user_id=$fixtureId ORDER BY access_date"
    $attendanceBefore=@(& docker exec $db psql -U postgres -d wrinklewars -At -c $attendanceSql)
    if($LASTEXITCODE -ne 0 -or $attendanceBefore.Count -lt 1){throw 'Missing attendance before restart'}
    Run 'docker' @('restart',$backend)
    Run 'docker' @('run','--rm','--network',$network,'-v',"${app}/src/test/load:/load:ro",'-v',"${state}:/state",'node:22-alpine','node','/load/remember-restart.mjs','after')
    $attendanceAfter=@(& docker exec $db psql -U postgres -d wrinklewars -At -c $attendanceSql)
    if($LASTEXITCODE -ne 0){throw 'Attendance read after restart failed'}
    foreach($row in $attendanceBefore){if($attendanceAfter -notcontains $row){throw 'An existing daily access row was lost across restart'}}
    Write-Host 'DAILY ACCESS RESTART SMOKE: SUCCESS (existing attendance rows preserved)' -ForegroundColor Green
    Write-Host 'LOAD TEST: SUCCESS (local isolated containers)' -ForegroundColor Green
} finally {
    if($backendCreated){
        # Preserve diagnostics before removing the test container, even if it exited.
        $savedPreference=$ErrorActionPreference
        try {
            $ErrorActionPreference='Continue'
            $log = & docker logs $backend 2>&1 | ForEach-Object { ([string]$_) -replace 'Using generated security password:.*','Using generated security password: [REDACTED]' }
            $log | Set-Content -Encoding UTF8 -LiteralPath $report
            Write-Host "Backend diagnostic log: $report"
        } catch { Write-Warning 'Could not save backend diagnostic log' } finally { $ErrorActionPreference=$savedPreference }
        & docker rm -f $backend
    }
    if($dbCreated){& docker stop $db}
    if($netCreated){& docker network rm $network}
    if($imageCreated){& docker image rm $image}
    if(Test-Path -LiteralPath $staff){Remove-Item -LiteralPath $staff -Force}
    if(Test-Path -LiteralPath $state){Remove-Item -LiteralPath $state -Recurse -Force}
}

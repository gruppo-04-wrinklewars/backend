[CmdletBinding()]
param([string]$PreviousBackend = '')
# Historical V8.3.3 runner: expects 121 tests including six private staff tests.
# For the current 144-test versioned regression use docs/TESTING.md and CI.
# Do not use this historical count as the final BE-80 acceptance criterion.
$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest
function Run([string]$Command,[string[]]$Arguments) {
    & $Command @Arguments
    if ($LASTEXITCODE -ne 0) { throw "$Command failed (exit $LASTEXITCODE)" }
}
$app = $PSScriptRoot
$suffix = [Guid]::NewGuid().ToString('N').Substring(0,10)
$network = "ww-v830-test-$suffix"
$db = "$network-db"
$dbName = 'wrinklewars_v830_test'
$password = [Guid]::NewGuid().ToString('N')
$netCreated = $false
$dbCreated = $false
try {
    if (-not (Test-Path -LiteralPath (Join-Path $app 'STAFF-CREDENTIALS.txt') -PathType Leaf)) { throw 'Missing local STAFF-CREDENTIALS.txt' }
    Run 'docker' @('info','--format','{{.ServerVersion}}')
    Run 'docker' @('network','create',$network); $netCreated = $true
    Run 'docker' @('run','--rm','-d','--name',$db,'--network',$network,'-e',"POSTGRES_DB=$dbName",'-e','POSTGRES_USER=postgres','-e',"POSTGRES_PASSWORD=$password",'postgres:17'); $dbCreated = $true
    $ready = $false
    for ($i=0; $i -lt 60; $i++) {
        & docker exec $db pg_isready -U postgres -d $dbName
        if ($LASTEXITCODE -eq 0) { $ready=$true; break }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) { throw 'Temporary PostgreSQL did not become ready' }
    $url="jdbc:postgresql://${db}:5432/$dbName"
    Run 'docker' @('run','--rm','--network',$network,'-v',"${app}:/app",'-v','ww-maven-cache:/root/.m2','-w','/app','-e','WW_ERASURE_DB_TEST=true','-e','WW_BE32_DB_TEST=true','maven:3.9-eclipse-temurin-21','mvn','-B','clean',"-Dspring.datasource.url=$url",'-Dspring.datasource.username=postgres',"-Dspring.datasource.password=$password",'-Dspring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect','-Dspring.jpa.hibernate.ddl-auto=update','-Dspring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true','test')
    $required=@{'MatchmakingServiceTest'=6;'MatchmakingPresenceTest'=4;'Be16To32PostgresTest'=8;'AccountErasurePostgresTest'=3;'ShopConcurrencyPostgresTest'=5;'StaffBootstrapCredentialsTest'=6;'BackofficeManagementTest'=9;'BackofficeManagementPostgresTest'=15;'BackofficeV830HttpPostgresTest'=13;'BackofficeV830RulesTest'=5}
    $total=0; $errors=0; $failures=0; $skipped=0
    foreach ($report in @(Get-ChildItem (Join-Path $app 'target/surefire-reports') -Filter 'TEST-*.xml')) {
        [xml]$xml=Get-Content -Raw -LiteralPath $report.FullName
        $suite=$xml.testsuite
        $total += [int]$suite.tests; $errors += [int]$suite.errors; $failures += [int]$suite.failures; $skipped += [int]$suite.skipped
        $name=($suite.name -split '\.')[-1]
        if ($required.ContainsKey($name) -and ([int]$suite.tests-[int]$suite.skipped) -eq $required[$name]) { $required.Remove($name) }
        Write-Host ('{0}: tests={1} errors={2} failures={3} skipped={4}' -f $suite.name,$suite.tests,$suite.errors,$suite.failures,$suite.skipped)
    }
    if ($total -ne 121 -or $errors -ne 0 -or $failures -ne 0 -or $skipped -ne 0 -or $required.Count -ne 0) { throw 'JUnit incomplete or failed' }
    Write-Host "JUNIT: tests=$total errors=$errors failures=$failures skipped=$skipped" -ForegroundColor Green
    # Optional migration check on a second disposable database, never on a game volume.
    if ($PreviousBackend) {
        $previous=(Resolve-Path -LiteralPath $PreviousBackend).Path
        if (-not (Test-Path (Join-Path $previous 'pom.xml'))) { throw 'PreviousBackend must point to the old backend directory' }
        if (-not (Test-Path (Join-Path $previous 'STAFF-CREDENTIALS.txt'))) { throw 'Previous local staff file missing' }
        $upgradeDb='wrinklewars_upgrade_test'
        Run 'docker' @('exec',$db,'createdb','-U','postgres',$upgradeDb)
        $upgradeUrl="jdbc:postgresql://${db}:5432/$upgradeDb"
        function BootTest([string]$source) {
            Run 'docker' @('run','--rm','--network',$network,'-v',"${source}:/app",'-v','ww-maven-cache:/root/.m2','-w','/app','maven:3.9-eclipse-temurin-21','mvn','-B','clean',"-Dspring.datasource.url=$upgradeUrl",'-Dspring.datasource.username=postgres',"-Dspring.datasource.password=$password",'-Dspring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect','-Dspring.jpa.hibernate.ddl-auto=update','-Dspring.jpa.properties.hibernate.hbm2ddl.halt_on_error=true','-Dtest=WrinkleWarsBackendApplicationTests','test')
        }
        function Sql([string]$query) {
            $out = & docker exec $db psql -U postgres -d $upgradeDb -v ON_ERROR_STOP=1 -At -c $query
            if ($LASTEXITCODE -ne 0) { throw 'Disposable migration SQL failed' }
            return ($out -join "`n")
        }
        BootTest $previous
        # A representative legacy announcement plus seeded account, deck, collection and pack records.
        $null = Sql "INSERT INTO static_pages (slug,title,content,created_at,updated_at) VALUES ('annuncio-upgrade-fixture','Legacy announcement','Preserve on upgrade',now(),now())"
        $snapshotSql = "SELECT 'users:'||count(*)||':'||coalesce(md5(string_agg(id::text||':'||username||':'||role_id||':'||credit_balance,',' ORDER BY id)),'') FROM users UNION ALL SELECT 'cards:'||count(*)||':'||coalesce(md5(string_agg(id::text||':'||name,',' ORDER BY id)),'') FROM cards UNION ALL SELECT 'decks:'||count(*)||':'||coalesce(md5(string_agg(id::text,',' ORDER BY id)),'') FROM decks UNION ALL SELECT 'instances:'||count(*)||':'||coalesce(md5(string_agg(id::text,',' ORDER BY id)),'') FROM card_instances UNION ALL SELECT 'packs:'||count(*)||':'||coalesce(md5(string_agg(id::text,',' ORDER BY id)),'') FROM pack_purchases UNION ALL SELECT 'publications:'||count(*)||':'||coalesce(md5(string_agg(id::text||':'||slug||':'||title||':'||content,',' ORDER BY id)),'') FROM static_pages ORDER BY 1"
        $before=Sql $snapshotSql
        # Preserve the full suite reports outside the source tree before running the migration smoke test.
        $fullReports=Join-Path $app 'target/surefire-reports'
        $savedReports=Join-Path ([System.IO.Path]::GetTempPath()) "ww-v830-reports-$suffix"
        Copy-Item -Recurse -LiteralPath $fullReports -Destination $savedReports
        BootTest $app
        $after=Sql $snapshotSql
        if ($before -ne $after) { throw 'Migration changed the preserved snapshot' }
        if ((Sql "SELECT count(*) FROM static_pages WHERE slug='annuncio-upgrade-fixture' AND publish_at IS NULL AND expire_at IS NULL") -ne '1') { throw 'Legacy announcement lost compatibility' }
        if ((Sql "SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_name='maintenance_window'") -ne '1') { throw 'Maintenance table missing after migration' }
        Write-Host "MIGRATION: SUCCESS on disposable database. Full suite reports: $savedReports" -ForegroundColor Green
    } else { Write-Host 'Migration check not run. Supply -PreviousBackend to include it.' -ForegroundColor Yellow }
    Write-Host 'BACKEND JUNIT AND MIGRATION CHECKS: SUCCESS' -ForegroundColor Green
} finally {
    if ($dbCreated) { & docker stop $db }
    if ($netCreated) { & docker network rm $network }
}

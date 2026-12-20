$ErrorActionPreference='Stop'
$repo = (Resolve-Path (Join-Path $PSScriptRoot '../..')).Path
$cache = "$env:USERPROFILE/.gradle/caches/modules-2/files-2.1"
$jdk = "C:/Users/grego/.pipecast-tools/jdk/jdk-17.0.20.1+1"
$deps = @('org.json/json/20250107','com.squareup.okhttp3/okhttp-jvm/5.3.0','com.squareup.okio/okio-jvm/3.18.2','org.jetbrains.kotlin/kotlin-stdlib/2.4.21','org.jsoup/jsoup/1.24.1')
$jars = foreach ($dep in $deps) { (Get-ChildItem (Join-Path $cache $dep) -Recurse -File -Filter '*.jar' | Select-Object -First 1).FullName }
$classes = Join-Path $repo 'app/build/intermediates/javac/freeDebug/compileFreeDebugJavaWithJavac/classes'
$classpath = (@($classes) + $jars) -join ';'
& "$jdk/bin/java.exe" --class-path $classpath (Join-Path $PSScriptRoot 'FeedAcceptance.java') (Join-Path $repo 'app/src/main/assets/metadata_sources.json') (Get-Content (Join-Path $PSScriptRoot 'feed-http.txt') -TotalCount 1)
exit $LASTEXITCODE

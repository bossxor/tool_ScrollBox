# Builds ScrollBox 1.0.18 (book fonts, EPUB with contents and images, two-line file rows, search button, no old server, status bar fix) from the unsigned 1.0.15 APK.
param(
    [Parameter(Mandatory = $true)][string]$WorkDirectory,
    [Parameter(Mandatory = $true)][string]$ApktoolJar,
    [string]$SourceApk,
    [string]$AndroidSdk = "$env:LOCALAPPDATA\Android\Sdk"
)

$ErrorActionPreference = 'Stop'
if (-not $SourceApk) { $SourceApk = "$PSScriptRoot\..\dist\ScrollBox-1.0.15-unsigned.apk" }
function Check($step) { if ($LASTEXITCODE -ne 0) { throw "$step failed" } }
$work = (New-Item -ItemType Directory -Path $WorkDirectory).FullName
$decoded = Join-Path $work 'decoded'
$androidJar = Join-Path $AndroidSdk 'platforms\android-35\android.jar'
$d8 = Join-Path $AndroidSdk 'build-tools\35.0.0\d8.bat'
java -jar $ApktoolJar d $SourceApk -o $decoded; Check 'APK decode'
$smali = Join-Path $decoded 'smali\com\bossxor\scrollbox'

function Patch($file, $pattern, $replacement, $count) {
    $path = Join-Path $smali $file
    $content = [IO.File]::ReadAllText($path).Replace("`r`n", "`n")
    $found = [regex]::Matches($content, $pattern).Count
    if ($found -ne $count) { throw "Expected $count patch anchor(s) in $file, found $found" }
    [IO.File]::WriteAllText($path, [regex]::Replace($content, $pattern, $replacement))
}

$epub = 'Lcom/bossxor/scrollbox/Epub;'
# .epub counts as a text file
Patch 'ij.smali' '(\.method public static a\(Ljava/lang/String;\)Lcom/bossxor/scrollbox/by;\n    \.locals 5\n\n    \.prologue\n)' ('$1' + "    invoke-static {p0}, $epub->is(Ljava/lang/String;)Z`n    move-result v0`n    if-eqz v0, :not_epub`n    sget-object v0, Lcom/bossxor/scrollbox/by;->c:Lcom/bossxor/scrollbox/by;`n    return-object v0`n    :not_epub`n") 1
# file search has its own extension list (p7 = the "text file" checkbox)
Patch 'el.smali' '(\.method private a\(Ljava/lang/String;ZZZZZZ\)Lcom/bossxor/scrollbox/by;\n    \.locals 4\n\n    \.prologue\n)' ('$1' + "    if-eqz p7, :not_epub`n    invoke-static {p1}, $epub->is(Ljava/lang/String;)Z`n    move-result v0`n    if-eqz v0, :not_epub`n    sget-object v0, Lcom/bossxor/scrollbox/by;->c:Lcom/bossxor/scrollbox/by;`n    return-object v0`n    :not_epub`n") 1
# the text loader reads the converted copy
Patch 'ji.smali' 'invoke-direct \{(\w+), (\w+)\}, Ljava/io/FileInputStream;-><init>\(Ljava/lang/String;\)V' ("invoke-static {`$2}, $epub->stream(Ljava/lang/String;)Ljava/io/FileInputStream;`n`n    move-result-object `$1") 3
# a book's own body font must be set before glyph widths are measured
Patch 'ji.smali' '(\.method private A\(\)V\n    \.locals \d+\n\n    \.prologue\n)' ('$1' + "    iget-object v0, p0, Lcom/bossxor/scrollbox/ji;->B:Landroid/graphics/Paint;`n`n    invoke-static {v0}, $epub->applyFont(Landroid/graphics/Paint;)V`n") 1
# wrapping must not split surrogate pairs (emoji, books that use rare code points)
Patch 'ji.smali' '(?s)(\.method private A\(\)V\n.*?\n)(    return-void\n)' ('$1' + "    iget-object v0, p0, Lcom/bossxor/scrollbox/ji;->L:[F`n`n    invoke-static {v0}, $epub->pairWidths([F)V`n`n" + '$2') 1
# never let the editor overwrite an epub
Patch 'TIVTextEditActivity.smali' '(iput-object v1, p0, Lcom/bossxor/scrollbox/TIVTextEditActivity;->c:Ljava/lang/String;\n)(\s+(?:\.line \d+\n\s+)?const-string v1, "FILE_POSITION")' ('$1' + "`n    invoke-static {p0, v1}, $epub->blockEdit(Landroid/app/Activity;Ljava/lang/String;)Z`n    move-result v1`n    if-eqz v1, :editable`n    return-void`n    :editable`n" + '$2') 1

# the old ad/web server is gone: never open a connection to it (callers see the same error as when offline)
Patch 'dc.smali' '(\.method public d\(Ljava/lang/String;\)Ljava/io/InputStream;\n    \.locals 5\n\n    \.prologue\n)' ('$1' + "    new-instance v0, Ljava/io/IOException;`n    invoke-direct {v0}, Ljava/io/IOException;-><init>()V`n    throw v0`n") 1
Patch 'os.smali' '(?s)(\.method public static a\(Landroid/content/Context;\)Ljava/lang/String;\n).*?(\.end method)' ('$1' + "    .locals 1`n`n    const-string v0, `"http://127.0.0.1:9`"`n`n    return-object v0`n" + '$2') 1
Patch 'os.smali' 'http://1\.226\.84\.150:3000' 'http://127.0.0.1:9' 1
# with the status bar shown the text started underneath it; also adds the epub buttons
Patch 'TIVTextViewerActivity.smali' '(Landroid/view/View;->setSystemUiVisibility\(I\)V\n)(\s+:try_end_0)' ('$1' + "`n    invoke-static {p0}, Lcom/bossxor/scrollbox/ViewerUi;->attach(Landroid/app/Activity;)V`n" + '$2') 1

$layout = Join-Path $decoded 'res\layout\list_main.xml'
$xml = [IO.File]::ReadAllText($layout)
if (-not $xml.Contains('android:text="ScrollBox 1.0.14"')) { throw 'Sidebar version label not found' }
[IO.File]::WriteAllText($layout, $xml.Replace('android:text="ScrollBox 1.0.14"', 'android:text="ScrollBox 1.0.18"'))
Copy-Item (Join-Path $PSScriptRoot 'res\list_item_icon_text.xml') (Join-Path $decoded 'res\layout\list_item_icon_text.xml') -Force
$yml = Join-Path $decoded 'apktool.yml'
$text = [IO.File]::ReadAllText($yml)
if ($text -notmatch 'versionCode: 115') { throw 'Source APK must be 1.0.15' }
[IO.File]::WriteAllText($yml, $text.Replace('versionCode: 115', 'versionCode: 118').Replace('versionName: 1.0.15', 'versionName: 1.0.18'))

# Compile against stubs of the legacy classes; only Epub, ViewerUi and SideExtra enter the APK.
$stubs = New-Item -ItemType Directory -Path (Join-Path $work 'stubs')
[IO.File]::WriteAllText("$stubs\SbUx.java", 'package com.bossxor.scrollbox; class SbUx { static android.content.Context appCtx() { return null; } }')
[IO.File]::WriteAllText("$stubs\TIVFileListActivity.java", 'package com.bossxor.scrollbox; class TIVFileListActivity extends android.app.Activity {}')
$classes = (New-Item -ItemType Directory -Path (Join-Path $work 'classes')).FullName
javac -encoding UTF-8 -source 8 -target 8 -cp $androidJar -d $classes "$stubs\SbUx.java" "$stubs\TIVFileListActivity.java" "$PSScriptRoot\java\Epub.java" "$PSScriptRoot\java\ViewerUi.java" "$PSScriptRoot\java\SideExtra.java"; Check 'javac'
$helpers = @(Get-ChildItem "$classes\com\bossxor\scrollbox\*.class" | Where-Object { $_.Name -match '^(Epub|ViewerUi|SideExtra)' } | ForEach-Object FullName)
$jar = Join-Path $work 'helper.zip'
& $d8 --min-api 9 --lib $androidJar --classpath $classes --output $jar @helpers; Check 'd8'
java -jar $ApktoolJar d --no-res (Copy-Item $jar "$work\helper.apk" -PassThru) -o "$work\helper-smali"; Check 'helper decode'
Remove-Item "$smali\SideExtra*.smali"
Copy-Item "$work\helper-smali\smali\com\bossxor\scrollbox\*.smali" $smali
$apk = Join-Path $work 'ScrollBox-1.0.18-unsigned.apk'
java -jar $ApktoolJar b $decoded -o $apk; Check 'APK build'
& (Join-Path $AndroidSdk 'build-tools\35.0.0\zipalign.exe') -f 4 $apk "$work\ScrollBox-1.0.18-aligned.apk"; Check 'zipalign'
Write-Output "$work\ScrollBox-1.0.18-aligned.apk"

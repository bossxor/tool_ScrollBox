param(
    [Parameter(Mandatory = $true)][string]$WorkDirectory,
    [string]$AndroidSdk = "$env:LOCALAPPDATA\Android\Sdk",
    [string]$SourceApk
)

$ErrorActionPreference = 'Stop'
$work = New-Item -ItemType Directory -Path $WorkDirectory
# must be the 1.0.14 APK; releases/ has since moved on (see README)
$source = if ($SourceApk) { $SourceApk } else { Join-Path $PSScriptRoot '..\releases\ScrollBox.apk' }
$decoded = Join-Path $work.FullName 'decoded'
$androidJar = Join-Path $AndroidSdk 'platforms\android-35\android.jar'
$d8 = Join-Path $AndroidSdk 'build-tools\35.0.0\d8.bat'

apktool d $source -o $decoded
if ($LASTEXITCODE -ne 0) { throw 'APK decode failed' }

function Replace-Once($path, $old, $new) {
    $content = [IO.File]::ReadAllText($path).Replace("`r`n", "`n")
    $old = $old.Replace("`r`n", "`n")
    $new = $new.Replace("`r`n", "`n")
    if ([regex]::Matches($content, [regex]::Escape($old)).Count -ne 1) {
        throw "Patch anchor must occur once in $path"
    }
    [IO.File]::WriteAllText($path, $content.Replace($old, $new))
}

$smali = Join-Path $decoded 'smali\com\bossxor\scrollbox'
$activity = Join-Path $smali 'TIVFileListActivity.smali'
$apply = 'Lcom/bossxor/scrollbox/FileOrder;->apply(Ljava/lang/String;Ljava/util/List;)V'
$sync = @'
    move-result v0

    goto :goto_0
.end method

.method public static a(Ljava/lang/String;Ljava/util/Vector;[Ljava/io/File;I[ZZZ)Z
'@
Replace-Once $activity $sync ($sync.Replace('    goto :goto_0', "    if-eqz v0, :goto_0`n    invoke-static {p1, p2}, $apply`n`n    goto :goto_0"))
$resume = @'
    :cond_5
    iget-object v0, p0, Lcom/bossxor/scrollbox/TIVFileListActivity;->A:Lcom/bossxor/scrollbox/gx;

    invoke-virtual {v0}, Lcom/bossxor/scrollbox/gx;->notifyDataSetChanged()V

    return-void

    .line 6614
'@
Replace-Once $activity $resume ($resume.Replace('    :cond_5', "    :cond_5`n    sget-object v0, Lcom/bossxor/scrollbox/TIVFileListActivity;->m:Ljava/lang/String;`n    iget-object v1, p0, Lcom/bossxor/scrollbox/TIVFileListActivity;->o:Ljava/util/Vector;`n    invoke-static {v0, v1}, $apply`n"))
$async = '    .line 1556'
Replace-Once (Join-Path $smali 'gw.smali') $async "    iget-object v0, p0, Lcom/bossxor/scrollbox/gw;->j:Ljava/lang/String;`n    iget-object v1, p0, Lcom/bossxor/scrollbox/gw;->d:Ljava/util/Vector;`n    invoke-static {v0, v1}, $apply`n`n$async"

$category = '    <PreferenceCategory android:title="@string/pref_set_common">'
$row = '        <ListPreference android:key="scrollbox_file_order" android:title="정렬 기준" android:dialogTitle="정렬 기준" android:summary="%s" android:defaultValue="name" android:entries="@array/scrollbox_file_order_labels" android:entryValues="@array/scrollbox_file_order_values" />'
Replace-Once (Join-Path $decoded 'res\xml\pref_setting_common.xml') $category "$category`n$row"
$arrays = @'
<resources>
    <string-array name="scrollbox_file_order_labels">
        <item>이름순</item>
        <item>최근 읽은 순</item>
    </string-array>
    <string-array name="scrollbox_file_order_values">
        <item>name</item>
        <item>recent</item>
    </string-array>
</resources>
'@
[IO.File]::WriteAllText((Join-Path $decoded 'res\values\scrollbox_file_order.xml'), $arrays)
Replace-Once (Join-Path $decoded 'apktool.yml') "  versionCode: 114`n  versionName: 1.0.14" "  versionCode: 115`n  versionName: 1.0.15"

# Compile against the legacy APK's class signatures. Only FileOrder classes enter the APK.
$stubs = Join-Path $work.FullName 'LegacyTypes.java'
$types = @'
package com.bossxor.scrollbox;
class SbUx { static android.content.Context appCtx() { return null; } }
class bw { String a; boolean c; }
class bx { bx(int mode) {} int compare(Object a, Object b) { return 0; } }
class ij {}
class dt { String c, e; }
'@
[IO.File]::WriteAllText($stubs, $types)
$classes = (New-Item -ItemType Directory -Path (Join-Path $work.FullName 'classes')).FullName
$dex = (New-Item -ItemType Directory -Path (Join-Path $work.FullName 'dex')).FullName
javac -encoding UTF-8 -source 8 -target 8 -cp $androidJar -d $classes $stubs (Join-Path $PSScriptRoot 'java\FileOrder.java')
if ($LASTEXITCODE -ne 0) { throw 'Java compile failed' }
$helpers = @(Get-ChildItem (Join-Path $classes 'com\bossxor\scrollbox') -Filter 'FileOrder*.class' | Select-Object -ExpandProperty FullName)
& $d8 --min-api 9 --lib $androidJar --output $dex @helpers
if ($LASTEXITCODE -ne 0) { throw 'DEX build failed' }
$helperArchive = Join-Path $work.FullName 'helper.apk'
jar cf $helperArchive -C $dex classes.dex
if ($LASTEXITCODE -ne 0) { throw 'Helper archive failed' }
apktool d --no-res $helperArchive -o (Join-Path $work.FullName 'helper-smali')
if ($LASTEXITCODE -ne 0) { throw 'Helper decode failed' }
Copy-Item (Join-Path $work.FullName 'helper-smali\smali\com\bossxor\scrollbox\FileOrder*.smali') $smali
apktool b $decoded -o (Join-Path $work.FullName 'ScrollBox-1.0.15-unsigned.apk')
$apk = Join-Path $work.FullName 'ScrollBox-1.0.15-unsigned.apk'
if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $apk)) { throw 'APK build failed' }
Write-Output $apk

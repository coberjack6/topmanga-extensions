# Build, sign and publish the TopManga extension from this PC (no GitHub Actions).
#   powershell -File tools\release.ps1            build + write the repo branch + push it
#   powershell -File tools\release.ps1 -NoPush    build + write, nothing pushed
# Before a release that changes the code: bump versionCode in src/en/topmanga/build.gradle.kts.
# The signing key lives outside the repo (D:\Dev\topmanga-signing). Losing it means every reader has to uninstall and
# reinstall the extension: keep a copy somewhere safe.
param([switch]$NoPush)
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$sign = 'D:\Dev\topmanga-signing'
$env:JAVA_HOME = 'D:\Dev\jdk25'
$env:ANDROID_HOME = 'D:\Dev\android-sdk'
Get-Content "$sign\secrets.env" | ForEach-Object { $k, $v = $_ -split '=', 2; Set-Item "env:$k" $v }

Copy-Item "$sign\signingkey.jks" "$root\signingkey.jks" -Force
try {
  Push-Location $root
  & .\gradlew.bat --no-daemon :src:en:topmanga:assembleRelease
  if ($LASTEXITCODE -ne 0) { throw "gradle failed ($LASTEXITCODE)" }
} finally {
  Pop-Location
  Remove-Item "$root\signingkey.jks" -Force -ErrorAction SilentlyContinue
}

# The repo branch is checked out in its own worktree next to the sources.
$repo = "$root\..\topmanga-extensions-repo"
if (-not (Test-Path "$repo\.git")) {
  if (git -C $root ls-remote --heads origin repo) {
    cmd /c "git -C `"$root`" fetch -q origin repo:repo 2>&1"
    git -C $root worktree add -q $repo repo
  } else {
    cmd /c "git -C `"$root`" worktree add -q --orphan -b repo `"$repo`" 2>&1"
  }
  git -C $repo config user.name coberjack6
  git -C $repo config user.email coberjack6@gmail.com
}
python -I "$root\tools\publish-repo.py" $repo
if ($LASTEXITCODE -ne 0) { throw "publish-repo.py failed" }

git -C $repo add -A
git -C $repo diff --cached --quiet
if ($LASTEXITCODE -eq 0) { Write-Host 'repo branch: nothing changed'; exit 0 }
git -C $repo commit -m "Update extensions repo"
if (-not $NoPush) { git -C $repo push origin repo }

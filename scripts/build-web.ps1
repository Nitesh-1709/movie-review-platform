# Rebuild the React app into the Spring Boot static folder (commit the result before deploying).
Push-Location "$PSScriptRoot\..\frontend"; npm run build; Pop-Location
$dst = "$PSScriptRoot\..\backend\src\main\resources\static"
Remove-Item $dst -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory $dst | Out-Null
Copy-Item "$PSScriptRoot\..\frontend\dist\*" $dst -Recurse

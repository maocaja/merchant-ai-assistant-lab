@echo off
setlocal EnableDelayedExpansion

call "%~dp0..\infra\env\dev.cmd"

set "PROFILE=%AWS_PROFILE%"
set "REGION=%AWS_REGION%"
set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"
set "PATH=%AWS_CLI%;%PATH%"

cd /d "%~dp0.."
set "ENVFILE=%CD%\.env"
set "ENVEXAMPLE=%CD%\.env.example"

echo.
echo === Merchant Corp - AWS CLI profile setup ===
echo.
echo Profile: %PROFILE%
echo Region:  %REGION%
echo.

where aws >nul 2>&1
if errorlevel 1 (
    echo AWS CLI not found. Install: winget install Amazon.AWSCLI
    pause
    exit /b 1
)

echo IAM Access Key ID + Secret Access Key required.
echo Console: IAM - Users - your user - Security credentials
echo.

aws configure --profile %PROFILE%
aws configure set region %REGION% --profile %PROFILE%
aws configure set output json --profile %PROFILE%

aws sts get-caller-identity --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    echo Authentication failed.
    aws sts get-caller-identity --profile %PROFILE% 2>&1
    pause
    exit /b 1
)

for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %PROFILE% --query Account --output text`) do set "ACCOUNT=%%A"
for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %PROFILE% --query Arn --output text`) do set "ARN=%%A"

echo Connected: Account=!ACCOUNT! ARN=!ARN!

if not exist "%ENVFILE%" if exist "%ENVEXAMPLE%" copy /Y "%ENVEXAMPLE%" "%ENVFILE%" >nul

powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$f='%ENVFILE%'; $c=if(Test-Path $f){Get-Content $f -Raw}else{''}; function SL($k,$v){ if($c -match ('(?m)^'+[regex]::Escape($k)+'=.*$')){$script:c=$c -replace ('(?m)^'+[regex]::Escape($k)+'=.*$'),($k+'='+$v)}else{$script:c=$k+'='+$v+[Environment]::NewLine+$c}}; SL 'AWS_PROFILE' '%PROFILE%'; SL 'AWS_REGION' '%REGION%'; SL 'AWS_ACCOUNT_ID' '%ACCOUNT%'; SL 'ENVIRONMENT' 'dev'; Set-Content $f $c.TrimEnd() -Encoding utf8"

echo .env updated. Test: aws sts get-caller-identity --profile %PROFILE%
pause

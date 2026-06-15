@echo off
setlocal EnableDelayedExpansion

set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"
set "PATH=%AWS_CLI%;%PATH%"

cd /d "%~dp0.."

echo.
echo === Merchant Corp - Teardown COMPLETO DEV (sin interaccion) ===
echo Orden: EKS -^> ECS/RDS/Lambda/S3 -^> IAM/ECR
echo.

where aws >nul 2>&1 || (echo AWS CLI not found & exit /b 1)

call "%~dp0teardown-eks-dev.cmd"
if errorlevel 1 (echo EKS teardown failed & exit /b 1)

call "%~dp0teardown-dev.cmd"
if errorlevel 1 (echo DEV teardown failed & exit /b 1)

echo.
echo === TODO APAGADO ===
exit /b 0

@echo off
REM Actualiza documentos RAG en S3 sin rebuild de imagen (operacion tipica en empresa)

set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"
set "PATH=%AWS_CLI%;%PATH%"

cd /d "%~dp0.."
call "%CD%\infra\env\dev.cmd"

for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %AWS_PROFILE% --query Account --output text`) do set "ACCOUNT=%%A"
set "S3_BUCKET=%S3_BUCKET_NAME_PREFIX%-%ACCOUNT%"

echo Sync docs/ -^> s3://%S3_BUCKET%/%S3_RAG_PREFIX%
aws s3 sync "%CD%\docs" "s3://%S3_BUCKET%/%S3_RAG_PREFIX%" --profile %AWS_PROFILE% --region %AWS_REGION%

echo.
echo Con Etapa 10 activa, Lambda recarga RAG automaticamente al detectar el .md en S3.
echo Si Lambda no esta desplegada, fuerza redeploy manual:
echo   aws ecs update-service --cluster %ECS_CLUSTER% --service %ECS_SERVICE% --force-new-deployment --profile %AWS_PROFILE% --region %AWS_REGION%
echo.
pause

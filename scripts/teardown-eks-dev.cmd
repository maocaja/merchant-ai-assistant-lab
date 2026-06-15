@echo off
setlocal EnableDelayedExpansion

set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"
set "PATH=%AWS_CLI%;%PATH%"

cd /d "%~dp0.."
call "%CD%\infra\env\dev.cmd"

set "PROFILE=%AWS_PROFILE%"
set "REGION=%AWS_REGION%"
set "CLUSTER=%EKS_CLUSTER_NAME%"

echo.
echo === Merchant Corp - Teardown EKS DEV ===
echo Cluster: %CLUSTER%
echo.

where aws >nul 2>&1 || (echo AWS CLI not found & exit /b 1)
where eksctl >nul 2>&1 || (echo eksctl not found & exit /b 1)

aws eks describe-cluster --name %CLUSTER% --region %REGION% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    echo EKS cluster %CLUSTER% no existe; saltando.
    goto :cleanup_iam
)

echo Eliminando cluster EKS (5-10 min)...
eksctl delete cluster --name %CLUSTER% --region %REGION% --profile %PROFILE% --wait
if errorlevel 1 (
    echo eksctl delete failed - check AWS console
    exit /b 1
)

:cleanup_iam
for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %PROFILE% --query Account --output text 2^>nul`) do set "ACCOUNT=%%A"

if defined ACCOUNT (
    echo Limpiando roles IAM EKS...
    aws iam delete-role-policy --role-name %EKS_POD_ROLE_NAME% --policy-name merchant-agent-dev-s3-rag-read --profile %PROFILE% 2>nul
    aws iam delete-role-policy --role-name %EKS_POD_ROLE_NAME% --policy-name merchant-agent-dev-bedrock-invoke --profile %PROFILE% 2>nul
    aws iam delete-role --role-name %EKS_POD_ROLE_NAME% --profile %PROFILE% 2>nul
    aws iam detach-role-policy --role-name %EKS_ALB_CONTROLLER_ROLE_NAME% --policy-arn arn:aws:iam::%ACCOUNT%:policy/%EKS_ALB_CONTROLLER_POLICY_NAME% --profile %PROFILE% 2>nul
    aws iam delete-role --role-name %EKS_ALB_CONTROLLER_ROLE_NAME% --profile %PROFILE% 2>nul
    aws iam delete-policy --policy-arn arn:aws:iam::%ACCOUNT%:policy/%EKS_ALB_CONTROLLER_POLICY_NAME% --profile %PROFILE% 2>nul
)

echo EKS teardown complete.
exit /b 0

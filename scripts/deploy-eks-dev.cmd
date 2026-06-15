@echo off
setlocal EnableDelayedExpansion

set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"
set "PATH=%AWS_CLI%;%PATH%"

cd /d "%~dp0.."
set "PROJECT_ROOT=%CD%"
call "%PROJECT_ROOT%\infra\env\dev.cmd"

set "PROFILE=%AWS_PROFILE%"
set "REGION=%AWS_REGION%"
set "REPO=%ECR_REPOSITORY%"
set "CLUSTER=%EKS_CLUSTER_NAME%"
set "NAMESPACE=%EKS_NAMESPACE%"
set "DEPLOYMENT=%EKS_DEPLOYMENT_NAME%"
set "POD_ROLE=%EKS_POD_ROLE_NAME%"
set "EKS_OUTPUT=%TEMP%\merchant-eks-setup.json"
set "MANIFEST_DIR=%TEMP%\merchant-eks-manifests"

echo.
echo === Merchant Corp - Deploy EKS DEV (Etapa 12) ===
echo Cluster:   %CLUSTER%
echo Namespace: %NAMESPACE%
echo.

where aws >nul 2>&1 || (echo AWS CLI not found & pause & exit /b 1)
where docker >nul 2>&1 || (echo Docker not found & pause & exit /b 1)
where kubectl >nul 2>&1 || (echo kubectl not found. Install: https://kubernetes.io/docs/tasks/tools/ & pause & exit /b 1)
where eksctl >nul 2>&1 || (echo eksctl not found. Install: https://eksctl.io/installation/ & pause & exit /b 1)
docker info >nul 2>&1 || (echo Docker Engine not running & pause & exit /b 1)

for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %PROFILE% --query Account --output text`) do set "ACCOUNT=%%A"
if not defined ACCOUNT (echo Run scripts\setup-aws-profile.cmd first & pause & exit /b 1)

set "S3_BUCKET=%S3_BUCKET_NAME_PREFIX%-%ACCOUNT%"
set "IMAGE=%ACCOUNT%.dkr.ecr.%REGION%.amazonaws.com/%REPO%:%IMAGE_TAG%"
set "POD_ROLE_ARN=arn:aws:iam::%ACCOUNT%:role/%POD_ROLE%"

echo Account: %ACCOUNT%
echo Image:   %IMAGE%
echo.

echo [1/8] ECR repository...
aws ecr describe-repositories --repository-names %REPO% --region %REGION% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws ecr create-repository --repository-name %REPO% --region %REGION% --profile %PROFILE% >nul
)

echo [2/8] Build imagen...
docker build -t %REPO%:%IMAGE_TAG% "%PROJECT_ROOT%"
if errorlevel 1 (echo Build failed & pause & exit /b 1)

echo [3/8] Push imagen a ECR...
for /f "usebackq delims=" %%P in (`aws ecr get-login-password --region %REGION% --profile %PROFILE%`) do set "ECR_PASS=%%P"
echo !ECR_PASS!| docker login --username AWS --password-stdin %ACCOUNT%.dkr.ecr.%REGION%.amazonaws.com
docker tag %REPO%:%IMAGE_TAG% %IMAGE%
docker push %IMAGE%
if errorlevel 1 (echo Push failed & pause & exit /b 1)

echo [4/8] EKS cluster + ALB controller (~15-20 min primera vez)...
powershell -NoProfile -ExecutionPolicy Bypass -File "%PROJECT_ROOT%\scripts\setup-eks.ps1" -Profile %PROFILE% -Region %REGION% -Account %ACCOUNT% -ClusterName %CLUSTER% -NodeGroupName %EKS_NODEGROUP_NAME% -Namespace %NAMESPACE% -PodRoleName %POD_ROLE% -AlbControllerRoleName %EKS_ALB_CONTROLLER_ROLE_NAME% -AlbControllerPolicyName %EKS_ALB_CONTROLLER_POLICY_NAME% -RdsSgName %RDS_SG_NAME% -S3Bucket %S3_BUCKET% -ProjectRoot "%PROJECT_ROOT%" -OutputFile "%EKS_OUTPUT%"
if errorlevel 1 (echo EKS setup failed & pause & exit /b 1)

echo [5/8] Namespace + manifiestos base...
for /f "usebackq delims=" %%R in (`powershell -NoProfile -Command "(Get-Content '%EKS_OUTPUT%' -Raw | ConvertFrom-Json).PodRoleArn"`) do set "POD_ROLE_ARN=%%R"
for /f "usebackq delims=" %%S in (`powershell -NoProfile -Command "(Get-Content '%EKS_OUTPUT%' -Raw | ConvertFrom-Json).PublicSubnetIds"`) do set "PUBLIC_SUBNET_IDS=%%S"
powershell -NoProfile -ExecutionPolicy Bypass -File "%PROJECT_ROOT%\scripts\render-eks-manifests.ps1" -ProjectRoot "%PROJECT_ROOT%" -OutputDir "%MANIFEST_DIR%" -ImageUri "%IMAGE%" -Region %REGION% -S3Bucket %S3_BUCKET% -Namespace %NAMESPACE% -DeploymentName %DEPLOYMENT% -PodRoleArn "%POD_ROLE_ARN%" -PublicSubnetIds "%PUBLIC_SUBNET_IDS%"
kubectl config use-context %CLUSTER%
kubectl apply -f "%MANIFEST_DIR%\namespace.yaml"
kubectl apply -f "%MANIFEST_DIR%\serviceaccount.yaml"
kubectl apply -f "%MANIFEST_DIR%\configmap.yaml"
if errorlevel 1 (echo kubectl apply base failed & pause & exit /b 1)

echo [6/8] Kubernetes secret + workload...
powershell -NoProfile -ExecutionPolicy Bypass -File "%PROJECT_ROOT%\scripts\sync-k8s-secret.ps1" -Profile %PROFILE% -Region %REGION% -SecretName %APP_CONFIG_SECRET_NAME% -Namespace %NAMESPACE% -KubeContext %CLUSTER%
if errorlevel 1 (echo K8s secret sync failed & pause & exit /b 1)
kubectl apply -f "%MANIFEST_DIR%\deployment.yaml"
kubectl apply -f "%MANIFEST_DIR%\service.yaml"
kubectl apply -f "%MANIFEST_DIR%\ingress.yaml"
if errorlevel 1 (echo kubectl apply workload failed & pause & exit /b 1)

echo [7/8] Esperando rollout...
kubectl rollout status deployment/%DEPLOYMENT% -n %NAMESPACE% --timeout=300s
if errorlevel 1 (echo Rollout failed & pause & exit /b 1)

echo [8/8] Ingress DNS + actualizar AGENT_BASE_URL...
set "EKS_ALB_DNS="
for /f "usebackq delims=" %%H in (`powershell -NoProfile -ExecutionPolicy Bypass -Command "$ns='%NAMESPACE%'; $ctx='%CLUSTER%'; $dns=''; for ($i=1; $i -le 40; $i++) { $dns = kubectl get ingress merchant-agent-ingress -n $ns --context $ctx -o jsonpath='{.status.loadBalancer.ingress[0].hostname}' 2>$null; if ($dns) { try { $h = Invoke-RestMethod -Uri ('http://' + $dns + '/actuator/health') -TimeoutSec 15; if ($h.status -eq 'UP') { Write-Output $dns; exit 0 } } catch {} }; Start-Sleep -Seconds 15 }; if ($dns) { Write-Output $dns }"`) do set "EKS_ALB_DNS=%%H"
if defined EKS_ALB_DNS (
    echo Ingress DNS: %EKS_ALB_DNS%
    set "SECRET_FILE=%TEMP%\merchant-secret.json"
    powershell -NoProfile -ExecutionPolicy Bypass -Command "$agentUrl='http://!EKS_ALB_DNS!'; $raw=aws secretsmanager get-secret-value --secret-id '%APP_CONFIG_SECRET_NAME%' --profile '%PROFILE%' --region '%REGION%' --query SecretString --output text; $data=$raw | ConvertFrom-Json; $obj=[ordered]@{MERCHANT_AI_ENABLED=$data.MERCHANT_AI_ENABLED;BEDROCK_MODEL_ID=$data.BEDROCK_MODEL_ID;MERCHANT_INTERNAL_TOKEN=$data.MERCHANT_INTERNAL_TOKEN;AGENT_BASE_URL=$agentUrl;DATABASE_URL=$data.DATABASE_URL;DATABASE_USERNAME=$data.DATABASE_USERNAME;DATABASE_PASSWORD=$data.DATABASE_PASSWORD}; $utf8=New-Object System.Text.UTF8Encoding $false; [System.IO.File]::WriteAllText('%SECRET_FILE%', ($obj|ConvertTo-Json -Compress), $utf8); aws secretsmanager put-secret-value --secret-id '%APP_CONFIG_SECRET_NAME%' --secret-string file://%SECRET_FILE% --profile '%PROFILE%' --region '%REGION%' | Out-Null"
) else (
    echo Ingress DNS not ready yet. Run: kubectl get ingress -n %NAMESPACE%
)

echo.
echo === EKS DEV DESPLEGADO ===
echo Cluster:   %CLUSTER%
echo Namespace: %NAMESPACE%
if defined EKS_ALB_DNS (
    echo URL:      http://%EKS_ALB_DNS%
    echo Health:   http://%EKS_ALB_DNS%/actuator/health
    echo Chat API: POST http://%EKS_ALB_DNS%/chat
    echo Traces:   GET http://%EKS_ALB_DNS%/agent-traces/{conversationId}
) else (
    echo kubectl get ingress merchant-agent-ingress -n %NAMESPACE%
)
echo Logs:     kubectl logs -f deployment/%DEPLOYMENT% -n %NAMESPACE%
echo Restart:  kubectl rollout restart deployment/%DEPLOYMENT% -n %NAMESPACE%
echo Apagar:   scripts\teardown-eks-dev.cmd
echo.
pause

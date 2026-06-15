@echo off
setlocal EnableDelayedExpansion

set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"
set "PATH=%AWS_CLI%;%PATH%"

cd /d "%~dp0.."
set "PROJECT_ROOT=%CD%"
call "%PROJECT_ROOT%\infra\env\dev.cmd"

set "PROFILE=%AWS_PROFILE%"
set "REGION=%AWS_REGION%"
set "CLUSTER=%ECS_CLUSTER%"
set "SERVICE=%ECS_SERVICE%"
set "REPO=%ECR_REPOSITORY%"
set "LOG_GROUP=%LOG_GROUP%"
set "SG_NAME=%SECURITY_GROUP_NAME%"
set "TASK_FAMILY=%TASK_DEFINITION_FAMILY%"

echo.
echo === Merchant Corp - Deploy DEV ===
echo Environment: %ENV%
echo Services:    S3, ECR, ECS Fargate, ALB, RDS, CloudWatch, IAM, Secrets Manager, Bedrock, Lambda
echo.

where aws >nul 2>&1 || (echo AWS CLI not found & pause & exit /b 1)
where docker >nul 2>&1 || (echo Docker not found & pause & exit /b 1)
docker info >nul 2>&1 || (echo Docker Engine not running & pause & exit /b 1)

for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %PROFILE% --query Account --output text`) do set "ACCOUNT=%%A"
if not defined ACCOUNT (echo Run scripts\setup-aws-profile.cmd first & pause & exit /b 1)

set "S3_BUCKET=%S3_BUCKET_NAME_PREFIX%-%ACCOUNT%"
set "IMAGE=%ACCOUNT%.dkr.ecr.%REGION%.amazonaws.com/%REPO%:%IMAGE_TAG%"
set "EXEC_ROLE_ARN=arn:aws:iam::%ACCOUNT%:role/%EXECUTION_ROLE_NAME%"
set "TASK_ROLE_ARN=arn:aws:iam::%ACCOUNT%:role/%TASK_ROLE_NAME%"

echo Account:   %ACCOUNT%
echo Region:    %REGION%
echo Cluster:   %CLUSTER%
echo S3:        s3://%S3_BUCKET%/%S3_RAG_PREFIX%
echo Image:     %IMAGE%
echo.

set "INTERNAL_TOKEN=merchant-dev-internal-%ACCOUNT%"
set "DB_PASSWORD=merchant-dev-db-%ACCOUNT%"
set "ALB_RDS_FILE=%TEMP%\merchant-alb-rds.json"

echo [1/16] S3 - documentos RAG...
aws s3api head-bucket --bucket %S3_BUCKET% --region %REGION% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws s3api create-bucket --bucket %S3_BUCKET% --region %REGION% --profile %PROFILE% >nul
)
aws s3 sync "%PROJECT_ROOT%\docs" "s3://%S3_BUCKET%/%S3_RAG_PREFIX%" --region %REGION% --profile %PROFILE%
aws s3 ls "s3://%S3_BUCKET%/%S3_RAG_PREFIX%" --region %REGION% --profile %PROFILE%

echo [2/16] ECR...
aws ecr describe-repositories --repository-names %REPO% --region %REGION% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws ecr create-repository --repository-name %REPO% --region %REGION% --profile %PROFILE% >nul
)

echo [3/16] Build imagen...
docker build -t %REPO%:%IMAGE_TAG% "%PROJECT_ROOT%"
if errorlevel 1 (echo Build failed & pause & exit /b 1)

echo [4/16] Push imagen a ECR...
for /f "usebackq delims=" %%P in (`aws ecr get-login-password --region %REGION% --profile %PROFILE%`) do set "ECR_PASS=%%P"
echo !ECR_PASS!| docker login --username AWS --password-stdin %ACCOUNT%.dkr.ecr.%REGION%.amazonaws.com
docker tag %REPO%:%IMAGE_TAG% %IMAGE%
docker push %IMAGE%
if errorlevel 1 (echo Push failed & pause & exit /b 1)

echo [5/16] CloudWatch...
aws logs create-log-group --log-group-name %LOG_GROUP% --region %REGION% --profile %PROFILE% 2>nul
aws logs put-retention-policy --log-group-name %LOG_GROUP% --retention-in-days 7 --region %REGION% --profile %PROFILE% 2>nul

echo [6/16] VPC + ECS security group...
aws ecs create-cluster --cluster-name %CLUSTER% --region %REGION% --profile %PROFILE% >nul 2>&1
for /f "usebackq delims=" %%V in (`aws ec2 describe-vpcs --filters "Name=isDefault,Values=true" --query "Vpcs[0].VpcId" --output text --region %REGION% --profile %PROFILE%`) do set "VPC=%%V"
for /f "usebackq delims=" %%S in (`aws ec2 describe-subnets --filters "Name=vpc-id,Values=%VPC%" --query "Subnets[0].SubnetId" --output text --region %REGION% --profile %PROFILE%`) do set "SUBNET1=%%S"
for /f "usebackq delims=" %%S in (`aws ec2 describe-subnets --filters "Name=vpc-id,Values=%VPC%" --query "Subnets[1].SubnetId" --output text --region %REGION% --profile %PROFILE%`) do set "SUBNET2=%%S"
set "SUBNET=%SUBNET1%"
set "SUBNETS=%SUBNET1%,%SUBNET2%"
if not defined VPC (echo VPC not found. Check AWS CLI filters and region. & pause & exit /b 1)
if not defined SUBNET1 (echo Subnet not found in VPC %VPC%. & pause & exit /b 1)
aws ec2 describe-security-groups --filters "Name=group-name,Values=%SG_NAME%" --query "SecurityGroups[0].GroupId" --output text --region %REGION% --profile %PROFILE% > "%TEMP%\sg.txt" 2>nul
set /p SG=<"%TEMP%\sg.txt"
if "!SG!"=="None" set "SG="
if not defined SG (
    aws ec2 create-security-group --group-name %SG_NAME% --description "Merchant agent DEV ECS" --vpc-id %VPC% --region %REGION% --profile %PROFILE% --query GroupId --output text > "%TEMP%\sg.txt"
    set /p SG=<"%TEMP%\sg.txt"
)

echo [7/16] RDS + ALB...
powershell -NoProfile -ExecutionPolicy Bypass -File "%PROJECT_ROOT%\scripts\setup-alb-rds.ps1" -Profile %PROFILE% -Region %REGION% -Account %ACCOUNT% -VpcId %VPC% -SubnetIds "%SUBNETS%" -EcsSecurityGroupId %SG% -RdsInstanceId %RDS_INSTANCE_ID% -DbName %DB_NAME% -DbUsername %DB_USERNAME% -DbPassword "%DB_PASSWORD%" -AlbName %ALB_NAME% -TargetGroupName %TARGET_GROUP_NAME% -AlbSgName %ALB_SG_NAME% -RdsSgName %RDS_SG_NAME% -DbSubnetGroupName %DB_SUBNET_GROUP_NAME% -OutputFile "%ALB_RDS_FILE%"
if errorlevel 1 (echo RDS/ALB setup failed & pause & exit /b 1)
for /f "usebackq delims=" %%D in (`powershell -NoProfile -Command "(Get-Content '%ALB_RDS_FILE%' -Raw | ConvertFrom-Json).AlbDns"`) do set "ALB_DNS=%%D"
for /f "usebackq delims=" %%T in (`powershell -NoProfile -Command "(Get-Content '%ALB_RDS_FILE%' -Raw | ConvertFrom-Json).TargetGroupArn"`) do set "TG_ARN=%%T"
for /f "usebackq delims=" %%U in (`powershell -NoProfile -Command "(Get-Content '%ALB_RDS_FILE%' -Raw | ConvertFrom-Json).AgentBaseUrl"`) do set "AGENT_BASE_URL=%%U"

echo [8/16] Secrets Manager...
set "SECRET_FILE=%TEMP%\merchant-secret.json"
powershell -NoProfile -ExecutionPolicy Bypass -Command "$infra=Get-Content '%ALB_RDS_FILE%' -Raw | ConvertFrom-Json; $secret=@{MERCHANT_AI_ENABLED='true';BEDROCK_MODEL_ID='%BEDROCK_MODEL_ID%';MERCHANT_INTERNAL_TOKEN='%INTERNAL_TOKEN%';AGENT_BASE_URL=$infra.AgentBaseUrl;DATABASE_URL=$infra.DatabaseUrl;DATABASE_USERNAME='%DB_USERNAME%';DATABASE_PASSWORD='%DB_PASSWORD%'} | ConvertTo-Json -Compress; $utf8=New-Object System.Text.UTF8Encoding $false; [System.IO.File]::WriteAllText('%SECRET_FILE%', $secret, $utf8); aws secretsmanager describe-secret --secret-id '%APP_CONFIG_SECRET_NAME%' --profile '%PROFILE%' --region '%REGION%' 2>$null | Out-Null; if ($LASTEXITCODE -ne 0) { aws secretsmanager create-secret --name '%APP_CONFIG_SECRET_NAME%' --secret-string file://%SECRET_FILE% --profile '%PROFILE%' --region '%REGION%' | Out-Null } else { aws secretsmanager put-secret-value --secret-id '%APP_CONFIG_SECRET_NAME%' --secret-string file://%SECRET_FILE% --profile '%PROFILE%' --region '%REGION%' | Out-Null }"
for /f "usebackq delims=" %%R in (`aws secretsmanager describe-secret --secret-id %APP_CONFIG_SECRET_NAME% --query ARN --output text --profile %PROFILE% --region %REGION%`) do set "APP_CONFIG_SECRET_ARN=%%R"
if not defined APP_CONFIG_SECRET_ARN (echo Secret ARN not found & pause & exit /b 1)

echo [9/16] IAM roles...
aws iam get-role --role-name %EXECUTION_ROLE_NAME% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws iam create-role --role-name %EXECUTION_ROLE_NAME% --profile %PROFILE% --assume-role-policy-document "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"Service\":\"ecs-tasks.amazonaws.com\"},\"Action\":\"sts:AssumeRole\"}]}" >nul
    aws iam attach-role-policy --role-name %EXECUTION_ROLE_NAME% --profile %PROFILE% --policy-arn arn:aws:iam::aws:policy/service-role/AmazonECSTaskExecutionRolePolicy >nul
)
set "SECRETS_POLICY={\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":[\"secretsmanager:GetSecretValue\"],\"Resource\":\"%APP_CONFIG_SECRET_ARN%\"}]}"
aws iam put-role-policy --role-name %EXECUTION_ROLE_NAME% --policy-name %IAM_POLICY_SECRETS_READ% --profile %PROFILE% --policy-document "%SECRETS_POLICY%" >nul

aws iam get-role --role-name %TASK_ROLE_NAME% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws iam create-role --role-name %TASK_ROLE_NAME% --profile %PROFILE% --assume-role-policy-document "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"Service\":\"ecs-tasks.amazonaws.com\"},\"Action\":\"sts:AssumeRole\"}]}" >nul
)
set "S3_POLICY={\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":[\"s3:ListBucket\"],\"Resource\":\"arn:aws:s3:::%S3_BUCKET%\"},{\"Effect\":\"Allow\",\"Action\":[\"s3:GetObject\"],\"Resource\":\"arn:aws:s3:::%S3_BUCKET%/*\"}]}"
aws iam put-role-policy --role-name %TASK_ROLE_NAME% --policy-name %IAM_POLICY_S3_READ% --profile %PROFILE% --policy-document "%S3_POLICY%" >nul
set "BEDROCK_POLICY={\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":[\"bedrock:InvokeModel\",\"bedrock:InvokeModelWithResponseStream\"],\"Resource\":\"*\"}]}"
aws iam put-role-policy --role-name %TASK_ROLE_NAME% --policy-name %IAM_POLICY_BEDROCK_INVOKE% --profile %PROFILE% --policy-document "%BEDROCK_POLICY%" >nul
ping 127.0.0.1 -n 11 >nul

echo [10/16] ECS task definition...
set "TASK_FILE=%PROJECT_ROOT%\infra\ecs\task-definition-dev.json"
set "TASK_RENDERED=%TEMP%\merchant-task-dev.json"
powershell -NoProfile -ExecutionPolicy Bypass -Command ^
  "$c=Get-Content '%TASK_FILE%' -Raw; $c=$c.Replace('__TASK_DEFINITION_FAMILY__','%TASK_FAMILY%'); $c=$c.Replace('__EXECUTION_ROLE_ARN__','%EXEC_ROLE_ARN%'); $c=$c.Replace('__TASK_ROLE_ARN__','%TASK_ROLE_ARN%'); $c=$c.Replace('__IMAGE_URI__','%IMAGE%'); $c=$c.Replace('__S3_BUCKET__','%S3_BUCKET%'); $c=$c.Replace('__LOG_GROUP__','%LOG_GROUP%'); $c=$c.Replace('__REGION__','%REGION%'); $c=$c.Replace('__APP_CONFIG_SECRET_ARN__','%APP_CONFIG_SECRET_ARN%'); $utf8=New-Object System.Text.UTF8Encoding $false; [System.IO.File]::WriteAllText('%TASK_RENDERED%', $c, $utf8)"
aws ecs register-task-definition --cli-input-json file://%TASK_RENDERED% --region %REGION% --profile %PROFILE% >nul
if errorlevel 1 (echo Task definition failed & pause & exit /b 1)

echo [11/16] ECS service + ALB target group...
aws ecs describe-services --cluster %CLUSTER% --services %SERVICE% --region %REGION% --profile %PROFILE% --query "services[0].status" --output text 2>nul | findstr /i ACTIVE >nul
if errorlevel 1 (
    aws ecs create-service --cluster %CLUSTER% --service-name %SERVICE% --task-definition %TASK_FAMILY% --desired-count 1 --launch-type FARGATE --network-configuration "awsvpcConfiguration={subnets=[%SUBNET%],securityGroups=[%SG%],assignPublicIp=ENABLED}" --load-balancers "targetGroupArn=%TG_ARN%,containerName=merchant-agent,containerPort=8080" --region %REGION% --profile %PROFILE% >nul
) else (
    aws ecs update-service --cluster %CLUSTER% --service %SERVICE% --task-definition %TASK_FAMILY% --load-balancers "targetGroupArn=%TG_ARN%,containerName=merchant-agent,containerPort=8080" --force-new-deployment --region %REGION% --profile %PROFILE% >nul
)

echo [12/16] Esperando ALB healthy...
set "ALB_READY="
for /L %%I in (1,1,30) do (
    ping 127.0.0.1 -n 11 >nul
    for /f "usebackq delims=" %%H in (`aws elbv2 describe-target-health --target-group-arn %TG_ARN% --query "TargetHealthDescriptions[?TargetHealth.State=='healthy'] | length(@)" --output text --region %REGION% --profile %PROFILE% 2^>nul`) do set "HEALTHY_COUNT=%%H"
    if "!HEALTHY_COUNT!"=="1" set "ALB_READY=1" & goto :done_alb_wait
)
:done_alb_wait

echo [13/16] Actualizar AGENT_BASE_URL en secreto...
if defined AGENT_BASE_URL (
    powershell -NoProfile -ExecutionPolicy Bypass -Command "$infra=Get-Content '%ALB_RDS_FILE%' -Raw | ConvertFrom-Json; $secret=@{MERCHANT_AI_ENABLED='true';BEDROCK_MODEL_ID='%BEDROCK_MODEL_ID%';MERCHANT_INTERNAL_TOKEN='%INTERNAL_TOKEN%';AGENT_BASE_URL=$infra.AgentBaseUrl;DATABASE_URL=$infra.DatabaseUrl;DATABASE_USERNAME='%DB_USERNAME%';DATABASE_PASSWORD='%DB_PASSWORD%'} | ConvertTo-Json -Compress; $utf8=New-Object System.Text.UTF8Encoding $false; [System.IO.File]::WriteAllText('%SECRET_FILE%', $secret, $utf8); aws secretsmanager put-secret-value --secret-id '%APP_CONFIG_SECRET_NAME%' --secret-string file://%SECRET_FILE% --profile '%PROFILE%' --region '%REGION%' | Out-Null"
)

echo [14/16] Lambda RAG sync...
set "LAMBDA_ROLE_ARN=arn:aws:iam::%ACCOUNT%:role/%LAMBDA_ROLE_NAME%"
aws iam get-role --role-name %LAMBDA_ROLE_NAME% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws iam create-role --role-name %LAMBDA_ROLE_NAME% --profile %PROFILE% --assume-role-policy-document "{\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Principal\":{\"Service\":\"lambda.amazonaws.com\"},\"Action\":\"sts:AssumeRole\"}]}" >nul
    aws iam attach-role-policy --role-name %LAMBDA_ROLE_NAME% --profile %PROFILE% --policy-arn arn:aws:iam::aws:policy/service-role/AWSLambdaBasicExecutionRole >nul
)
set "LAMBDA_SECRETS_POLICY={\"Version\":\"2012-10-17\",\"Statement\":[{\"Effect\":\"Allow\",\"Action\":[\"secretsmanager:GetSecretValue\"],\"Resource\":\"%APP_CONFIG_SECRET_ARN%\"}]}"
aws iam put-role-policy --role-name %LAMBDA_ROLE_NAME% --policy-name %IAM_POLICY_LAMBDA_SECRETS% --profile %PROFILE% --policy-document "%LAMBDA_SECRETS_POLICY%" >nul
ping 127.0.0.1 -n 11 >nul

set "LAMBDA_DIR=%PROJECT_ROOT%\infra\lambda\rag-doc-changed"
set "LAMBDA_ZIP=%TEMP%\merchant-rag-lambda.zip"
powershell -NoProfile -ExecutionPolicy Bypass -Command "Compress-Archive -Path '%LAMBDA_DIR%\handler.py' -DestinationPath '%LAMBDA_ZIP%' -Force"
aws logs create-log-group --log-group-name %LAMBDA_LOG_GROUP% --region %REGION% --profile %PROFILE% 2>nul

aws lambda get-function --function-name %LAMBDA_FUNCTION_NAME% --region %REGION% --profile %PROFILE% >nul 2>&1
if errorlevel 1 (
    aws lambda create-function --function-name %LAMBDA_FUNCTION_NAME% --runtime python3.12 --handler handler.handler --role %LAMBDA_ROLE_ARN% --zip-file fileb://%LAMBDA_ZIP% --timeout 30 --environment "Variables={APP_CONFIG_SECRET_NAME=%APP_CONFIG_SECRET_NAME%}" --region %REGION% --profile %PROFILE% >nul
) else (
    aws lambda update-function-code --function-name %LAMBDA_FUNCTION_NAME% --zip-file fileb://%LAMBDA_ZIP% --region %REGION% --profile %PROFILE% >nul
    aws lambda update-function-configuration --function-name %LAMBDA_FUNCTION_NAME% --handler handler.handler --timeout 30 --environment "Variables={APP_CONFIG_SECRET_NAME=%APP_CONFIG_SECRET_NAME%}" --region %REGION% --profile %PROFILE% >nul
)
if errorlevel 1 (echo Lambda deploy failed & pause & exit /b 1)

echo [15/16] S3 event notification...
for /f "usebackq delims=" %%L in (`aws lambda get-function --function-name %LAMBDA_FUNCTION_NAME% --query Configuration.FunctionArn --output text --region %REGION% --profile %PROFILE%`) do set "LAMBDA_ARN=%%L"
if defined LAMBDA_ARN (
    aws lambda add-permission --function-name %LAMBDA_FUNCTION_NAME% --statement-id %S3_NOTIFICATION_ID% --action lambda:InvokeFunction --principal s3.amazonaws.com --source-arn arn:aws:s3:::%S3_BUCKET% --source-account %ACCOUNT% --region %REGION% --profile %PROFILE% >nul 2>&1
    set "S3_NOTIFY_FILE=%TEMP%\merchant-s3-notify.json"
    powershell -NoProfile -ExecutionPolicy Bypass -Command "$cfg=@{LambdaFunctionConfigurations=@(@{Id='%S3_NOTIFICATION_ID%';LambdaFunctionArn='%LAMBDA_ARN%';Events=@('s3:ObjectCreated:*');Filter=@{Key=@{FilterRules=@(@{Name='prefix';Value='%S3_RAG_PREFIX%'},@{Name='suffix';Value='.md'})}}})}; $utf8=New-Object System.Text.UTF8Encoding $false; [System.IO.File]::WriteAllText('%TEMP%\merchant-s3-notify.json', ($cfg|ConvertTo-Json -Depth 6), $utf8)"
    aws s3api put-bucket-notification-configuration --bucket %S3_BUCKET% --notification-configuration file://%TEMP%/merchant-s3-notify.json --region %REGION% --profile %PROFILE% >nul
)

echo [16/16] Listo.

echo.
echo === DEV DESPLEGADO ===
echo S3:       s3://%S3_BUCKET%/%S3_RAG_PREFIX%
echo RDS:      %RDS_INSTANCE_ID%
echo ALB:      %ALB_NAME%
echo Secret:   %APP_CONFIG_SECRET_NAME%
echo Bedrock:  %BEDROCK_MODEL_ID%
echo Lambda:   %LAMBDA_FUNCTION_NAME%
echo Cluster:  %CLUSTER%
echo Service:  %SERVICE%
if defined ALB_DNS (
    echo URL:      http://%ALB_DNS%
    echo Health:   http://%ALB_DNS%/actuator/health
    echo Chat API: POST http://%ALB_DNS%/chat
    echo Traces:   GET http://%ALB_DNS%/agent-traces/{conversationId}
) else (
    echo Revisa ECS/ALB en consola: us-east-1
)
echo Logs:     aws logs tail %LOG_GROUP% --follow --profile %PROFILE% --region %REGION%
echo Apagar:   scripts\teardown-dev.cmd
echo.
pause

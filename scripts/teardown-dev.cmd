@echo off

setlocal EnableDelayedExpansion



set "AWS_CLI=C:\Program Files\Amazon\AWSCLIV2"

set "PATH=%AWS_CLI%;%PATH%"



cd /d "%~dp0.."

call "%CD%\infra\env\dev.cmd"



set "PROFILE=%AWS_PROFILE%"

set "REGION=%AWS_REGION%"



echo.

echo === Merchant Corp - Teardown DEV ===

echo.



where aws >nul 2>&1 || (echo AWS CLI not found & exit /b 1)



for /f "usebackq delims=" %%A in (`aws sts get-caller-identity --profile %PROFILE% --query Account --output text 2^>nul`) do set "ACCOUNT=%%A"

if not defined ACCOUNT (echo AWS profile %PROFILE% not configured & exit /b 1)



set "S3_BUCKET=%S3_BUCKET_NAME_PREFIX%-%ACCOUNT%"



echo [1/14] ECS service %ECS_SERVICE%...

aws ecs update-service --cluster %ECS_CLUSTER% --service %ECS_SERVICE% --desired-count 0 --region %REGION% --profile %PROFILE% >nul 2>&1

ping 127.0.0.1 -n 6 >nul

aws ecs delete-service --cluster %ECS_CLUSTER% --service %ECS_SERVICE% --force --region %REGION% --profile %PROFILE% >nul 2>&1



echo [2/14] ALB ECS + target group...

for /f "usebackq delims=" %%A in (`aws elbv2 describe-load-balancers --names %ALB_NAME% --query "LoadBalancers[0].LoadBalancerArn" --output text --region %REGION% --profile %PROFILE% 2^>nul`) do set "ALB_ARN=%%A"

if defined ALB_ARN if not "!ALB_ARN!"=="None" (

    for /f "usebackq delims=" %%L in (`aws elbv2 describe-listeners --load-balancer-arn !ALB_ARN! --query "Listeners[].ListenerArn" --output text --region %REGION% --profile %PROFILE% 2^>nul`) do (

        for %%X in (%%L) do aws elbv2 delete-listener --listener-arn %%X --region %REGION% --profile %PROFILE% >nul 2>&1

    )

    aws elbv2 delete-load-balancer --load-balancer-arn !ALB_ARN! --region %REGION% --profile %PROFILE% >nul 2>&1

)

ping 127.0.0.1 -n 16 >nul

for /f "usebackq delims=" %%T in (`aws elbv2 describe-target-groups --names %TARGET_GROUP_NAME% --query "TargetGroups[0].TargetGroupArn" --output text --region %REGION% --profile %PROFILE% 2^>nul`) do (

    if not "%%T"=="None" aws elbv2 delete-target-group --target-group-arn %%T --region %REGION% --profile %PROFILE% >nul 2>&1

)



echo [3/14] ALB EKS (Ingress)...

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0teardown-cleanup.ps1" -Profile %PROFILE% -Region %REGION% -DeleteEksAlbs



echo [4/14] RDS %RDS_INSTANCE_ID%...

aws rds delete-db-instance --db-instance-identifier %RDS_INSTANCE_ID% --skip-final-snapshot --delete-automated-backups --region %REGION% --profile %PROFILE% >nul 2>&1

aws rds delete-db-subnet-group --db-subnet-group-name %DB_SUBNET_GROUP_NAME% --region %REGION% --profile %PROFILE% >nul 2>&1



echo [5/14] S3 notification + Lambda %LAMBDA_FUNCTION_NAME%...

aws s3api put-bucket-notification-configuration --bucket %S3_BUCKET% --notification-configuration "{}" --region %REGION% --profile %PROFILE% >nul 2>&1

aws lambda delete-function --function-name %LAMBDA_FUNCTION_NAME% --region %REGION% --profile %PROFILE% >nul 2>&1

aws logs delete-log-group --log-group-name %LAMBDA_LOG_GROUP% --region %REGION% --profile %PROFILE% >nul 2>&1



echo [6/14] ECS cluster %ECS_CLUSTER%...

aws ecs delete-cluster --cluster %ECS_CLUSTER% --region %REGION% --profile %PROFILE% >nul 2>&1

ping 127.0.0.1 -n 6 >nul

aws ecs delete-cluster --cluster %ECS_CLUSTER% --region %REGION% --profile %PROFILE% >nul 2>&1



echo [7/14] S3 bucket %S3_BUCKET%...

aws s3 rm "s3://%S3_BUCKET%" --recursive --region %REGION% --profile %PROFILE% >nul 2>&1

aws s3api delete-bucket --bucket %S3_BUCKET% --region %REGION% --profile %PROFILE% >nul 2>&1



echo [8/14] ECR repository %ECR_REPOSITORY%...

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0teardown-cleanup.ps1" -Profile %PROFILE% -Region %REGION% -EcrRepository %ECR_REPOSITORY% -DeleteEcrRepository



echo [9/14] CloudWatch %LOG_GROUP%...

aws logs delete-log-group --log-group-name %LOG_GROUP% --region %REGION% --profile %PROFILE% >nul 2>&1

aws logs delete-log-group --log-group-name %EKS_LOG_GROUP% --region %REGION% --profile %PROFILE% >nul 2>&1



echo [10/14] Security groups...

for %%N in (%SECURITY_GROUP_NAME% %ALB_SG_NAME% %RDS_SG_NAME%) do (

    for /f "usebackq delims=" %%G in (`aws ec2 describe-security-groups --filters "Name=group-name,Values=%%N" --query "SecurityGroups[0].GroupId" --output text --region %REGION% --profile %PROFILE% 2^>nul`) do (

        if not "%%G"=="None" aws ec2 delete-security-group --group-id %%G --region %REGION% --profile %PROFILE% >nul 2>&1

    )

)



echo [11/14] Secrets Manager %APP_CONFIG_SECRET_NAME%...

aws secretsmanager delete-secret --secret-id %APP_CONFIG_SECRET_NAME% --force-delete-without-recovery --profile %PROFILE% --region %REGION% >nul 2>&1



echo [12/14] IAM roles ECS/Lambda...

powershell -NoProfile -ExecutionPolicy Bypass -File "%~dp0teardown-cleanup.ps1" -Profile %PROFILE% -Region %REGION% -IamRoles "%EXECUTION_ROLE_NAME%,%TASK_ROLE_NAME%,%LAMBDA_ROLE_NAME%"



echo [13/14] ECS task definitions...

for /f "usebackq delims=" %%R in (`aws ecs list-task-definitions --family-prefix %TASK_DEFINITION_FAMILY% --profile %PROFILE% --region %REGION% --query "taskDefinitionArns" --output text 2^>nul`) do (

    for %%D in (%%R) do aws ecs deregister-task-definition --task-definition %%D --profile %PROFILE% --region %REGION% >nul 2>&1

)



echo [14/14] Verificacion...

powershell -NoProfile -ExecutionPolicy Bypass -Command ^

  "$p='%PROFILE%'; $r='%REGION%'; $ok=$true; " ^

  "$checks=@(@{N='ECS';C={$r=aws ecs describe-clusters --clusters %ECS_CLUSTER% --profile $p --region $r 2^>^&1|ConvertFrom-Json; if($r.clusters -and $r.clusters[0].status){$r.clusters[0].status}else{'deleted'}}}," ^

  "@{N='RDS';C={aws rds describe-db-instances --db-instance-identifier %RDS_INSTANCE_ID% --profile $p --region $r 2^>^&1}}," ^

  "@{N='Lambda';C={aws lambda get-function --function-name %LAMBDA_FUNCTION_NAME% --profile $p --region $r 2^>^&1}}," ^

  "@{N='ECR';C={aws ecr describe-repositories --repository-names %ECR_REPOSITORY% --profile $p --region $r 2^>^&1}}," ^

  "@{N='Secret';C={aws secretsmanager describe-secret --secret-id %APP_CONFIG_SECRET_NAME% --profile $p --region $r 2^>^&1}}); " ^

  "foreach($c in $checks){$out=& $c.C 2^>^&1|Out-String; $out=$out.Trim(); if($out -and $out -notmatch 'NotFound|ResourceNotFound|NoSuchBucket|does not exist|DBInstanceNotFound|NoSuchEntity|deleted|INACTIVE'){Write-Host ('  PENDIENTE: '+$c.N+' -> '+$out); $ok=$false}}; " ^

  "if($ok){Write-Host '  Todo eliminado.'}; exit [int](!$ok)"



echo.

echo === DEV APAGADO ===

exit /b 0



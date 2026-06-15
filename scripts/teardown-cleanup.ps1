param(
    [string]$Profile = "merchant",
    [string]$Region = "us-east-1",
    [string]$Account = "",
    [string]$EcrRepository = "merchant-agent-service",
    [Parameter(ValueFromRemainingArguments = $true)]
    [string[]]$IamRoles = @(),
    [switch]$DeleteEcrRepository,
    [switch]$DeleteEksAlbs
)

$ErrorActionPreference = "Continue"

# cmd /c pasa "role1,role2,role3" como un solo string
if ($IamRoles.Count -eq 1 -and $IamRoles[0] -match ",") {
    $IamRoles = $IamRoles[0] -split "," | ForEach-Object { $_.Trim() } | Where-Object { $_ }
}

function Invoke-AwsQuiet {
    param([string[]]$AwsArgs)
    & aws @AwsArgs --profile $Profile --region $Region 2>$null | Out-Null
}

function Remove-IamRoleCompletely {
    param([string]$RoleName)
    if (-not $RoleName) { return }
    $exists = $true
    & aws iam get-role --role-name $RoleName --profile $Profile 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) { return }

    $inline = & aws iam list-role-policies --role-name $RoleName --profile $Profile --query "PolicyNames" --output text 2>$null
    foreach ($p in ($inline -split "\s+")) {
        if ($p) { Invoke-AwsQuiet @("iam", "delete-role-policy", "--role-name", $RoleName, "--policy-name", $p) }
    }
    $attached = & aws iam list-attached-role-policies --role-name $RoleName --profile $Profile --query "AttachedPolicies[].PolicyArn" --output text 2>$null
    foreach ($arn in ($attached -split "\s+")) {
        if ($arn) { Invoke-AwsQuiet @("iam", "detach-role-policy", "--role-name", $RoleName, "--policy-arn", $arn) }
    }
    Invoke-AwsQuiet @("iam", "delete-role", "--role-name", $RoleName)
    Write-Host "  IAM role deleted: $RoleName"
}

function Remove-EcrRepositoryCompletely {
    param([string]$RepositoryName)
    if (-not $RepositoryName) { return }
    & aws ecr describe-repositories --repository-names $RepositoryName --profile $Profile --region $Region 2>$null | Out-Null
    if ($LASTEXITCODE -ne 0) { return }

    do {
        $digests = & aws ecr list-images --repository-name $RepositoryName --profile $Profile --region $Region --query "imageIds" --output json 2>$null
        if ($LASTEXITCODE -ne 0 -or -not $digests -or $digests -eq "[]") { break }
        $ids = $digests | ConvertFrom-Json
        if (-not $ids -or $ids.Count -eq 0) { break }
        $batch = ($ids | ConvertTo-Json -Compress)
        $batchFile = Join-Path $env:TEMP "merchant-ecr-delete.json"
        [System.IO.File]::WriteAllText($batchFile, $batch)
        Invoke-AwsQuiet @("ecr", "batch-delete-image", "--repository-name", $RepositoryName, "--image-ids", "file://$batchFile")
    } while ($true)

    Invoke-AwsQuiet @("ecr", "delete-repository", "--repository-name", $RepositoryName, "--force")
    Write-Host "  ECR repository deleted: $RepositoryName"
}

function Remove-EksIngressAlbs {
    $arns = & aws elbv2 describe-load-balancers --profile $Profile --region $Region `
        --query "LoadBalancers[?contains(DNSName, 'k8s-merchant-merchant')].LoadBalancerArn" --output text 2>$null
    foreach ($albArn in ($arns -split "\s+")) {
        if (-not $albArn) { continue }
        $listeners = & aws elbv2 describe-listeners --load-balancer-arn $albArn --profile $Profile --region $Region `
            --query "Listeners[].ListenerArn" --output text 2>$null
        foreach ($listenerArn in ($listeners -split "\s+")) {
            if ($listenerArn) { Invoke-AwsQuiet @("elbv2", "delete-listener", "--listener-arn", $listenerArn) }
        }
        Invoke-AwsQuiet @("elbv2", "delete-load-balancer", "--load-balancer-arn", $albArn)
        Write-Host "  EKS ALB deleted: $albArn"
    }
}

if ($DeleteEksAlbs) { Remove-EksIngressAlbs }

if ($DeleteEcrRepository) { Remove-EcrRepositoryCompletely -RepositoryName $EcrRepository }

foreach ($role in $IamRoles) {
    Remove-IamRoleCompletely -RoleName $role
}

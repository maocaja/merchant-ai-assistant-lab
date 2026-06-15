param(
    [string]$Profile = "merchant",
    [string]$Region = "us-east-1",
    [string]$Account = "",
    [string]$VpcId = "",
    [string]$SubnetIds = "",
    [string]$EcsSecurityGroupId = "",
    [string]$RdsInstanceId = "merchant-agent-dev-db",
    [string]$DbName = "merchant_agent",
    [string]$DbUsername = "merchant_admin",
    [string]$DbPassword = "",
    [string]$AlbName = "merchant-agent-dev-alb",
    [string]$TargetGroupName = "merchant-agent-dev-tg",
    [string]$AlbSgName = "merchant-agent-dev-alb-sg",
    [string]$RdsSgName = "merchant-agent-dev-rds-sg",
    [string]$DbSubnetGroupName = "merchant-agent-dev-db-subnets",
    [string]$OutputFile = ""
)

$ErrorActionPreference = "Stop"

function Invoke-Aws {
    param([string[]]$AwsArgs)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $result = & aws @AwsArgs --profile $Profile --region $Region --output json 2>&1
        if ($LASTEXITCODE -ne 0) { throw ($result | Out-String).Trim() }
        if ([string]::IsNullOrWhiteSpace($result)) { return $null }
        return ($result | Out-String).Trim() | ConvertFrom-Json
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Invoke-AwsText {
    param([string[]]$AwsArgs)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $result = & aws @AwsArgs --profile $Profile --region $Region --output text 2>&1
        if ($LASTEXITCODE -ne 0) { throw ($result | Out-String).Trim() }
        return ($result | Out-String).Trim()
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Test-AwsExists {
    param([string[]]$AwsArgs)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & aws @AwsArgs --profile $Profile --region $Region 2>$null | Out-Null
        return ($LASTEXITCODE -eq 0)
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Invoke-AwsQuiet {
    param([string[]]$AwsArgs)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & aws @AwsArgs --profile $Profile --region $Region 2>$null | Out-Null
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Invoke-AwsWait {
    param([string[]]$AwsArgs)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $result = & aws @AwsArgs --profile $Profile --region $Region 2>&1
        if ($LASTEXITCODE -ne 0) { throw ($result | Out-String).Trim() }
    } finally {
        $ErrorActionPreference = $prev
    }
}

function Get-AwsTextOrNull {
    param([string[]]$AwsArgs)
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        $result = & aws @AwsArgs --profile $Profile --region $Region --output text 2>&1
        if ($LASTEXITCODE -ne 0) { return $null }
        $text = ($result | Out-String).Trim()
        if ($text -eq "None" -or [string]::IsNullOrWhiteSpace($text)) { return $null }
        return $text
    } finally {
        $ErrorActionPreference = $prev
    }
}

$subnetList = $SubnetIds.Split(",") | ForEach-Object { $_.Trim() } | Where-Object { $_ }
if ($subnetList.Count -lt 2) { throw "At least two subnet IDs are required for ALB/RDS." }

# RDS security group
$rdsSgId = Invoke-AwsText @("ec2", "describe-security-groups", "--filters", "Name=group-name,Values=$RdsSgName", "--query", "SecurityGroups[0].GroupId")
if ($rdsSgId -eq "None" -or [string]::IsNullOrWhiteSpace($rdsSgId)) {
    $rdsSgId = Invoke-AwsText @("ec2", "create-security-group", "--group-name", $RdsSgName, "--description", "Merchant agent DEV RDS", "--vpc-id", $VpcId, "--query", "GroupId")
}
Invoke-AwsQuiet @("ec2", "authorize-security-group-ingress", "--group-id", $rdsSgId, "--protocol", "tcp", "--port", "5432", "--source-group", $EcsSecurityGroupId)

# DB subnet group
if (-not (Test-AwsExists @("rds", "describe-db-subnet-groups", "--db-subnet-group-name", $DbSubnetGroupName))) {
    Invoke-Aws @("rds", "create-db-subnet-group", "--db-subnet-group-name", $DbSubnetGroupName, "--db-subnet-group-description", "Merchant agent DEV RDS subnets", "--subnet-ids", $subnetList[0], $subnetList[1]) | Out-Null
}

# RDS instance
if (-not (Test-AwsExists @("rds", "describe-db-instances", "--db-instance-identifier", $RdsInstanceId))) {
    Write-Host "Creating RDS instance $RdsInstanceId (5-10 min)..."
    Invoke-Aws @(
        "rds", "create-db-instance",
        "--db-instance-identifier", $RdsInstanceId,
        "--db-instance-class", "db.t4g.micro",
        "--engine", "postgres",
        "--engine-version", "16",
        "--master-username", $DbUsername,
        "--master-user-password", $DbPassword,
        "--allocated-storage", "20",
        "--db-name", $DbName,
        "--db-subnet-group-name", $DbSubnetGroupName,
        "--vpc-security-group-ids", $rdsSgId,
        "--backup-retention-period", "0",
        "--no-publicly-accessible",
        "--no-multi-az"
    ) | Out-Null
}

Write-Host "Waiting for RDS $RdsInstanceId..."
Invoke-AwsWait @("rds", "wait", "db-instance-available", "--db-instance-identifier", $RdsInstanceId)

$rdsHost = Invoke-AwsText @("rds", "describe-db-instances", "--db-instance-identifier", $RdsInstanceId, "--query", "DBInstances[0].Endpoint.Address")
$databaseUrl = "jdbc:postgresql://${rdsHost}:5432/${DbName}"

# ALB security group
$albSgId = Invoke-AwsText @("ec2", "describe-security-groups", "--filters", "Name=group-name,Values=$AlbSgName", "--query", "SecurityGroups[0].GroupId")
if ($albSgId -eq "None" -or [string]::IsNullOrWhiteSpace($albSgId)) {
    $albSgId = Invoke-AwsText @("ec2", "create-security-group", "--group-name", $AlbSgName, "--description", "Merchant agent DEV ALB", "--vpc-id", $VpcId, "--query", "GroupId")
    Invoke-AwsQuiet @("ec2", "authorize-security-group-ingress", "--group-id", $albSgId, "--protocol", "tcp", "--port", "80", "--cidr", "0.0.0.0/0")
}

# ECS accepts traffic only from ALB
Invoke-AwsQuiet @("ec2", "authorize-security-group-ingress", "--group-id", $EcsSecurityGroupId, "--protocol", "tcp", "--port", "8080", "--source-group", $albSgId)

# ALB
$albArn = Get-AwsTextOrNull @("elbv2", "describe-load-balancers", "--names", $AlbName, "--query", "LoadBalancers[0].LoadBalancerArn")
if (-not $albArn) {
    $alb = Invoke-Aws @("elbv2", "create-load-balancer", "--name", $AlbName, "--type", "application", "--scheme", "internet-facing", "--security-groups", $albSgId, "--subnets", $subnetList[0], $subnetList[1])
    $albArn = $alb.LoadBalancers[0].LoadBalancerArn
}

$albDns = Invoke-AwsText @("elbv2", "describe-load-balancers", "--load-balancer-arns", $albArn, "--query", "LoadBalancers[0].DNSName")

# Target group
$tgArn = Get-AwsTextOrNull @("elbv2", "describe-target-groups", "--names", $TargetGroupName, "--query", "TargetGroups[0].TargetGroupArn")
if (-not $tgArn) {
    $tg = Invoke-Aws @(
        "elbv2", "create-target-group",
        "--name", $TargetGroupName,
        "--protocol", "HTTP",
        "--port", "8080",
        "--vpc-id", $VpcId,
        "--target-type", "ip",
        "--health-check-path", "/actuator/health",
        "--health-check-interval-seconds", "30",
        "--healthy-threshold-count", "2",
        "--unhealthy-threshold-count", "3"
    )
    $tgArn = $tg.TargetGroups[0].TargetGroupArn
}

# Listener
$listeners = Invoke-Aws @("elbv2", "describe-listeners", "--load-balancer-arn", $albArn)
if (-not $listeners.Listeners -or $listeners.Listeners.Count -eq 0) {
    Invoke-Aws @("elbv2", "create-listener", "--load-balancer-arn", $albArn, "--protocol", "HTTP", "--port", "80", "--default-actions", "Type=forward,TargetGroupArn=$tgArn") | Out-Null
}

$result = @{
    RdsHost = $rdsHost
    DatabaseUrl = $databaseUrl
    AlbArn = $albArn
    AlbDns = $albDns
    TargetGroupArn = $tgArn
    AlbSecurityGroupId = $albSgId
    RdsSecurityGroupId = $rdsSgId
    AgentBaseUrl = "http://$albDns"
}

Write-Host "RDS endpoint: $rdsHost"
Write-Host "ALB DNS:      $albDns"

if ($OutputFile) {
    $utf8 = New-Object System.Text.UTF8Encoding $false
    [System.IO.File]::WriteAllText($OutputFile, ($result | ConvertTo-Json -Compress), $utf8)
}

return $result

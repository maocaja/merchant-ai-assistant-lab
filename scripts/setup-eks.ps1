param(
    [string]$Profile = "merchant",
    [string]$Region = "us-east-1",
    [string]$Account = "",
    [string]$ClusterName = "merchant-agent-dev-eks",
    [string]$NodeGroupName = "merchant-agent-dev-ng",
    [string]$Namespace = "merchant-dev",
    [string]$PodRoleName = "merchant-agent-dev-eks-pod-role",
    [string]$AlbControllerRoleName = "merchant-agent-dev-alb-controller-role",
    [string]$AlbControllerPolicyName = "merchant-agent-dev-alb-controller-policy",
    [string]$RdsSgName = "merchant-agent-dev-rds-sg",
    [string]$S3Bucket = "",
    [string]$ProjectRoot = "",
    [string]$OutputFile = ""
)

$ErrorActionPreference = "Stop"
$utf8 = New-Object System.Text.UTF8Encoding $false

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

function Get-IrsaTrustPolicyJson {
    param(
        [string]$OidcArn,
        [string]$OidcHost,
        [string]$ServiceAccountSubject
    )
    return (@{
        Version = "2012-10-17"
        Statement = @(@{
            Effect = "Allow"
            Principal = @{ Federated = $OidcArn }
            Action = "sts:AssumeRoleWithWebIdentity"
            Condition = @{
                StringEquals = @{
                    "${oidcHost}:aud" = "sts.amazonaws.com"
                    "${oidcHost}:sub" = $ServiceAccountSubject
                }
            }
        })
    } | ConvertTo-Json -Compress -Depth 6)
}

function Sync-IrsaRoleTrust {
    param(
        [string]$RoleName,
        [string]$OidcArn,
        [string]$OidcHost,
        [string]$ServiceAccountSubject
    )
    $trust = Get-IrsaTrustPolicyJson -OidcArn $OidcArn -OidcHost $OidcHost -ServiceAccountSubject $ServiceAccountSubject
    $trustFile = Join-Path $env:TEMP "merchant-eks-trust-$RoleName.json"
    [System.IO.File]::WriteAllText($trustFile, $trust, $utf8)
    Invoke-AwsQuiet @("iam", "update-assume-role-policy", "--role-name", $RoleName, "--policy-document", "file://$trustFile")
    Write-Host "Synced IRSA trust for role $RoleName (OIDC: $OidcHost)"
}

function Get-RenderedClusterConfig {
    param(
        [string]$ClusterName,
        [string]$NodeGroupName,
        [string]$VpcId,
        [string]$PublicSubnetsYaml
    )
    $clusterTemplate = Join-Path $ProjectRoot "infra\eks\cluster.yaml"
    $clusterRendered = Join-Path $env:TEMP "merchant-eks-cluster.yaml"
    $clusterContent = Get-Content $clusterTemplate -Raw
    $clusterContent = $clusterContent.Replace("__EKS_CLUSTER_NAME__", $ClusterName)
    $clusterContent = $clusterContent.Replace("__EKS_NODEGROUP_NAME__", $NodeGroupName)
    $clusterContent = $clusterContent.Replace("__REGION__", $Region)
    $clusterContent = $clusterContent.Replace("__VPC_ID__", $VpcId)
    $clusterContent = $clusterContent.Replace("__PUBLIC_SUBNETS_YAML__", $PublicSubnetsYaml)
    [System.IO.File]::WriteAllText($clusterRendered, $clusterContent, $utf8)
    return $clusterRendered
}

if (-not $Account) {
    $Account = Invoke-AwsText @("sts", "get-caller-identity", "--query", "Account")
}

$eksctl = Get-Command eksctl -ErrorAction SilentlyContinue
if (-not $eksctl) {
    throw "eksctl not found. Install: https://eksctl.io/installation/"
}

# --- VPC (misma que ECS/RDS) ---
$vpcId = Invoke-AwsText @("ec2", "describe-vpcs", "--filters", "Name=isDefault,Values=true", "--query", "Vpcs[0].VpcId")
$subnetRows = Invoke-Aws @(
    "ec2", "describe-subnets",
    "--filters", "Name=vpc-id,Values=$vpcId",
    "--query", "Subnets[0:2].{Id:SubnetId,Az:AvailabilityZone}"
)
$publicSubnetsYaml = ($subnetRows | ForEach-Object { "      $($_.Az):`n        id: $($_.Id)" }) -join "`n"
$publicSubnetIds = ($subnetRows | ForEach-Object { $_.Id }) -join ","
if (-not $publicSubnetsYaml) { throw "Need at least two subnets in VPC $vpcId for EKS." }
Write-Host "EKS VPC: $vpcId (shared with ECS/RDS)"
Write-Host "EKS subnets: $publicSubnetIds"

$clusterRendered = Get-RenderedClusterConfig -ClusterName $ClusterName -NodeGroupName $NodeGroupName -VpcId $vpcId -PublicSubnetsYaml $publicSubnetsYaml

# --- Cluster ---
$clusterWasPreExisting = Test-AwsExists @("eks", "describe-cluster", "--name", $ClusterName)
if ($clusterWasPreExisting) {
    $existingVpc = Invoke-AwsText @("eks", "describe-cluster", "--name", $ClusterName, "--query", "cluster.resourcesVpcConfig.vpcId")
    if ($existingVpc -ne $vpcId) {
        throw "Cluster $ClusterName exists in VPC $existingVpc but RDS/ECS use $vpcId. Run teardown-eks-dev.cmd and redeploy."
    }
    Write-Host "EKS cluster $ClusterName already exists in correct VPC."
} else {
    Write-Host "Creating EKS cluster $ClusterName in VPC $vpcId (15-20 min)..."
    & eksctl create cluster -f $clusterRendered --profile $Profile
    if ($LASTEXITCODE -ne 0) { throw "eksctl create cluster failed" }
}

# --- Node group (recover if cluster exists but NG was interrupted) ---
$nodeGroupExists = Test-AwsExists @("eks", "describe-nodegroup", "--cluster-name", $ClusterName, "--nodegroup-name", $NodeGroupName)
if (-not $nodeGroupExists) {
    if ($clusterWasPreExisting) {
        Write-Host "Creating node group $NodeGroupName (~3 min)..."
        & eksctl create nodegroup -f $clusterRendered --profile $Profile
        if ($LASTEXITCODE -ne 0) { throw "eksctl create nodegroup failed" }
    } else {
        Write-Host "Waiting for node group $NodeGroupName from cluster create..."
        for ($i = 1; $i -le 24; $i++) {
            Start-Sleep -Seconds 15
            $nodeGroupExists = Test-AwsExists @("eks", "describe-nodegroup", "--cluster-name", $ClusterName, "--nodegroup-name", $NodeGroupName)
            if ($nodeGroupExists) { break }
        }
        if (-not $nodeGroupExists) {
            Write-Host "Node group still missing; creating $NodeGroupName..."
            & eksctl create nodegroup -f $clusterRendered --profile $Profile
            if ($LASTEXITCODE -ne 0) { throw "eksctl create nodegroup failed" }
        }
    }
} else {
    Write-Host "Node group $NodeGroupName already exists."
}

Invoke-AwsQuiet @("eks", "update-kubeconfig", "--name", $ClusterName, "--alias", $ClusterName)

# --- OIDC provider (eksctl usually creates it) ---
$oidcIssuer = Invoke-AwsText @("eks", "describe-cluster", "--name", $ClusterName, "--query", "cluster.identity.oidc.issuer")
$oidcHost = $oidcIssuer -replace "^https://", ""
$oidcArn = "arn:aws:iam::${Account}:oidc-provider/$oidcHost"
if (-not (Test-AwsExists @("iam", "get-open-id-connect-provider", "--open-id-connect-provider-arn", $oidcArn))) {
    Write-Host "Associating OIDC provider..."
    & eksctl utils associate-iam-oidc-provider --cluster $ClusterName --region $Region --profile $Profile --approve
    if ($LASTEXITCODE -ne 0) { throw "OIDC association failed" }
}

# --- Pod IRSA role (S3 + Bedrock) ---
$podRoleArn = "arn:aws:iam::${Account}:role/$PodRoleName"
$podSaSubject = "system:serviceaccount:${Namespace}:merchant-agent"
if (-not (Test-AwsExists @("iam", "get-role", "--role-name", $PodRoleName))) {
    Write-Host "Creating pod IAM role $PodRoleName..."
    $trust = Get-IrsaTrustPolicyJson -OidcArn $oidcArn -OidcHost $oidcHost -ServiceAccountSubject $podSaSubject
    $trustFile = Join-Path $env:TEMP "merchant-eks-pod-trust.json"
    [System.IO.File]::WriteAllText($trustFile, $trust, $utf8)
    Invoke-AwsQuiet @("iam", "create-role", "--role-name", $PodRoleName, "--assume-role-policy-document", "file://$trustFile")
    $s3PolicyFile = Join-Path $env:TEMP "merchant-eks-s3-policy.json"
    $s3Policy = "{""Version"":""2012-10-17"",""Statement"":[{""Effect"":""Allow"",""Action"":[""s3:ListBucket""],""Resource"":""arn:aws:s3:::$S3Bucket""},{""Effect"":""Allow"",""Action"":[""s3:GetObject""],""Resource"":""arn:aws:s3:::$S3Bucket/*""}]}"
    [System.IO.File]::WriteAllText($s3PolicyFile, $s3Policy, $utf8)
    $bedrockPolicyFile = Join-Path $env:TEMP "merchant-eks-bedrock-policy.json"
    [System.IO.File]::WriteAllText($bedrockPolicyFile, '{"Version":"2012-10-17","Statement":[{"Effect":"Allow","Action":["bedrock:InvokeModel","bedrock:InvokeModelWithResponseStream"],"Resource":"*"}]}', $utf8)
    Invoke-AwsQuiet @("iam", "put-role-policy", "--role-name", $PodRoleName, "--policy-name", "merchant-agent-dev-s3-rag-read", "--policy-document", "file://$s3PolicyFile")
    Invoke-AwsQuiet @("iam", "put-role-policy", "--role-name", $PodRoleName, "--policy-name", "merchant-agent-dev-bedrock-invoke", "--policy-document", "file://$bedrockPolicyFile")
} else {
    Write-Host "Pod IAM role $PodRoleName already exists; syncing OIDC trust..."
    Sync-IrsaRoleTrust -RoleName $PodRoleName -OidcArn $oidcArn -OidcHost $oidcHost -ServiceAccountSubject $podSaSubject
}

# --- AWS Load Balancer Controller ---
$k8sVersion = Invoke-AwsText @("eks", "describe-cluster", "--name", $ClusterName, "--query", "cluster.version")
$albSaSubject = "system:serviceaccount:kube-system:aws-load-balancer-controller"
$albControllerRoleArn = "arn:aws:iam::${Account}:role/$AlbControllerRoleName"
$addonExists = $false
try {
    $addons = Invoke-Aws @("eks", "list-addons", "--cluster-name", $ClusterName)
    if ($addons.addons -contains "aws-load-balancer-controller") { $addonExists = $true }
} catch { }

$albControllerInstalled = $addonExists
if (-not $albControllerInstalled) {
    $prev = $ErrorActionPreference
    $ErrorActionPreference = "Continue"
    try {
        & kubectl get deployment aws-load-balancer-controller -n kube-system --context $ClusterName 2>$null | Out-Null
        $albControllerInstalled = ($LASTEXITCODE -eq 0)
    } finally {
        $ErrorActionPreference = $prev
    }
}

if (-not $albControllerInstalled) {
    Write-Host "Installing AWS Load Balancer Controller addon..."
    $policyUrl = "https://raw.githubusercontent.com/kubernetes-sigs/aws-load-balancer-controller/v2.11.0/docs/install/iam_policy.json"
    $policyFile = Join-Path $env:TEMP "merchant-alb-controller-policy.json"
    Invoke-WebRequest -Uri $policyUrl -OutFile $policyFile -UseBasicParsing
    if (-not (Test-AwsExists @("iam", "get-policy", "--policy-arn", "arn:aws:iam::${Account}:policy/$AlbControllerPolicyName"))) {
        Invoke-AwsQuiet @("iam", "create-policy", "--policy-name", $AlbControllerPolicyName, "--policy-document", "file://$policyFile")
    }
    $policyArn = "arn:aws:iam::${Account}:policy/$AlbControllerPolicyName"
    & eksctl create iamserviceaccount `
        --cluster $ClusterName `
        --namespace kube-system `
        --name aws-load-balancer-controller `
        --role-name $AlbControllerRoleName `
        --attach-policy-arn $policyArn `
        --override-existing-serviceaccounts `
        --approve `
        --region $Region `
        --profile $Profile
    if ($LASTEXITCODE -ne 0) { throw "ALB controller service account failed" }
    $addonOk = $false
    $addonVersion = Get-AwsTextOrNull @("eks", "describe-addon-versions", "--addon-name", "aws-load-balancer-controller", "--kubernetes-version", $k8sVersion, "--query", "addons[0].addonVersions[0].addonVersion")
    if ($addonVersion) {
        & eksctl create addon `
            --cluster $ClusterName `
            --name aws-load-balancer-controller `
            --version $addonVersion `
            --service-account-role-arn $albControllerRoleArn `
            --force `
            --region $Region `
            --profile $Profile
        if ($LASTEXITCODE -eq 0) { $addonOk = $true }
    }
    if (-not $addonOk) {
        Write-Host "eksctl addon unavailable; installing via Helm..."
        $helm = Get-Command helm -ErrorAction SilentlyContinue
        if (-not $helm) { throw "Helm not found. Install: winget install Helm.Helm" }
        & helm repo add eks https://aws.github.io/eks-charts 2>$null
        & helm repo update
        $vpcId = Invoke-AwsText @("eks", "describe-cluster", "--name", $ClusterName, "--query", "cluster.resourcesVpcConfig.vpcId")
        & helm upgrade --install aws-load-balancer-controller eks/aws-load-balancer-controller `
            -n kube-system `
            --set clusterName=$ClusterName `
            --set serviceAccount.create=false `
            --set serviceAccount.name=aws-load-balancer-controller `
            --set region=$Region `
            --set vpcId=$vpcId
        if ($LASTEXITCODE -ne 0) { throw "Helm ALB controller install failed" }
    }
} else {
    Write-Host "AWS Load Balancer Controller already installed."
}

if (Test-AwsExists @("iam", "get-role", "--role-name", $AlbControllerRoleName)) {
    Sync-IrsaRoleTrust -RoleName $AlbControllerRoleName -OidcArn $oidcArn -OidcHost $oidcHost -ServiceAccountSubject $albSaSubject
    $kubectl = Get-Command kubectl -ErrorAction SilentlyContinue
    if ($kubectl) {
        $prev = $ErrorActionPreference
        $ErrorActionPreference = "Continue"
        try {
            & kubectl rollout restart deployment/aws-load-balancer-controller -n kube-system --context $ClusterName 2>$null | Out-Null
            if ($LASTEXITCODE -eq 0) {
                Write-Host "Restarted ALB controller to pick up IRSA trust."
            }
        } finally {
            $ErrorActionPreference = $prev
        }
    }
}

# --- RDS access from EKS nodes ---
$rdsSgId = Get-AwsTextOrNull @("ec2", "describe-security-groups", "--filters", "Name=group-name,Values=$RdsSgName", "--query", "SecurityGroups[0].GroupId")
if ($rdsSgId) {
    $nodeSgId = Get-AwsTextOrNull @(
        "ec2", "describe-security-groups",
        "--filters", "Name=tag:eks:cluster-name,Values=$ClusterName", "Name=group-name,Values=*$NodeGroupName*",
        "--query", "SecurityGroups[0].GroupId"
    )
    if (-not $nodeSgId) {
        $nodeSgId = Get-AwsTextOrNull @(
            "ec2", "describe-security-groups",
            "--filters", "Name=tag:aws:eks:cluster-name,Values=$ClusterName",
            "--query", "SecurityGroups[?contains(GroupName, 'Node')].GroupId | [0]"
        )
    }
    if ($nodeSgId) {
        Write-Host "Allowing RDS access from EKS node SG $nodeSgId..."
        Invoke-AwsQuiet @("ec2", "authorize-security-group-ingress", "--group-id", $rdsSgId, "--protocol", "tcp", "--port", "5432", "--source-group", $nodeSgId)
    }
}

$result = @{
    ClusterName = $ClusterName
    Namespace = $Namespace
    PodRoleArn = $podRoleArn
    KubeContext = $ClusterName
    PublicSubnetIds = $publicSubnetIds
}

Write-Host "EKS cluster ready: $ClusterName"
Write-Host "Pod role ARN:       $podRoleArn"

if ($OutputFile) {
    [System.IO.File]::WriteAllText($OutputFile, ($result | ConvertTo-Json -Compress), $utf8)
}

return $result

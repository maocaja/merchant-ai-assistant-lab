param(
    [string]$ProjectRoot = "",
    [string]$OutputDir = "",
    [string]$ImageUri = "",
    [string]$Region = "us-east-1",
    [string]$S3Bucket = "",
    [string]$Namespace = "merchant-dev",
    [string]$DeploymentName = "merchant-agent",
    [string]$PodRoleArn = "",
    [string]$PublicSubnetIds = ""
)

$ErrorActionPreference = "Stop"

if (-not $OutputDir) { $OutputDir = Join-Path $env:TEMP "merchant-eks-manifests" }
if (Test-Path $OutputDir) { Remove-Item $OutputDir -Recurse -Force }
New-Item -ItemType Directory -Path $OutputDir | Out-Null

$sourceDir = Join-Path $ProjectRoot "infra\eks"
$files = @("namespace.yaml", "serviceaccount.yaml", "configmap.yaml", "deployment.yaml", "service.yaml", "ingress.yaml")
$utf8 = New-Object System.Text.UTF8Encoding $false

foreach ($file in $files) {
    $content = Get-Content (Join-Path $sourceDir $file) -Raw
    $content = $content.Replace("__EKS_NAMESPACE__", $Namespace)
    $content = $content.Replace("__EKS_DEPLOYMENT_NAME__", $DeploymentName)
    $content = $content.Replace("__IMAGE_URI__", $ImageUri)
    $content = $content.Replace("__REGION__", $Region)
    $content = $content.Replace("__S3_BUCKET__", $S3Bucket)
    $content = $content.Replace("__EKS_POD_ROLE_ARN__", $PodRoleArn)
    $content = $content.Replace("__EKS_PUBLIC_SUBNET_IDS__", $PublicSubnetIds)
    [System.IO.File]::WriteAllText((Join-Path $OutputDir $file), $content, $utf8)
}

Write-Host "Rendered manifests: $OutputDir"
return $OutputDir

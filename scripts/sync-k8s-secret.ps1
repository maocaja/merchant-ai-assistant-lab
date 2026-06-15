param(
    [string]$Profile = "merchant",
    [string]$Region = "us-east-1",
    [string]$SecretName = "merchant-agent-dev/app-config",
    [string]$Namespace = "merchant-dev",
    [string]$K8sSecretName = "merchant-agent-secrets",
    [string]$KubeContext = ""
)

$ErrorActionPreference = "Stop"

$prev = $ErrorActionPreference
$ErrorActionPreference = "Continue"
$raw = & aws secretsmanager get-secret-value --secret-id $SecretName --profile $Profile --region $Region --query SecretString --output text 2>&1
$ErrorActionPreference = $prev
if ($LASTEXITCODE -ne 0) { throw ($raw | Out-String).Trim() }

$data = $raw | ConvertFrom-Json
$keys = @(
    "MERCHANT_AI_ENABLED",
    "BEDROCK_MODEL_ID",
    "MERCHANT_INTERNAL_TOKEN",
    "DATABASE_URL",
    "DATABASE_USERNAME",
    "DATABASE_PASSWORD"
)

$envFile = Join-Path $env:TEMP "merchant-k8s-secret.env"
$lines = New-Object System.Collections.Generic.List[string]
foreach ($key in $keys) {
    if ($data.PSObject.Properties.Name -contains $key) {
        $value = [string]$data.$key
        $lines.Add("${key}=${value}")
    }
}
$utf8 = New-Object System.Text.UTF8Encoding $false
[System.IO.File]::WriteAllText($envFile, ($lines -join "`n"), $utf8)

if ($KubeContext) {
    kubectl config use-context $KubeContext | Out-Null
}

kubectl delete secret $K8sSecretName -n $Namespace --ignore-not-found | Out-Null
kubectl create secret generic $K8sSecretName -n $Namespace --from-env-file=$envFile
if ($LASTEXITCODE -ne 0) { throw "kubectl create secret failed" }

Write-Host "Kubernetes secret $K8sSecretName synced in namespace $Namespace"

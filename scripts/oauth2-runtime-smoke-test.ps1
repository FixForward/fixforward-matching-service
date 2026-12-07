[CmdletBinding()]
param(
    [string]$IdentityBaseUrl = "http://localhost:8081",
    [string]$RepairRequestBaseUrl = "http://localhost:8082",
    [string]$ProviderBaseUrl = "http://localhost:8083",
    [string]$MatchingBaseUrl = "http://localhost:8080",
    [string]$RepairRequestId = $env:OAUTH2_TEST_REPAIR_REQUEST_ID,
    [string]$ProductCategoryId = $env:OAUTH2_TEST_PRODUCT_CATEGORY_ID,
    [string]$City = $env:OAUTH2_TEST_CITY,
    [string]$State = $env:OAUTH2_TEST_STATE,
    [string]$PostalCode = $env:OAUTH2_TEST_POSTAL_CODE,
    [string]$AvailableAt = (Get-Date).ToUniversalTime().ToString("o")
)
$ErrorActionPreference = "Stop"
$clientId = $env:MATCHING_OAUTH2_CLIENT_ID
$clientSecret = $env:MATCHING_OAUTH2_CLIENT_SECRET
$issuer = $env:OAUTH2_ISSUER
$audience = if ($env:OAUTH2_AUDIENCE) { $env:OAUTH2_AUDIENCE } else { "fixforward-internal-services" }
$customerJwt = $env:OAUTH2_TEST_CUSTOMER_JWT
$expectedOutcome = $env:OAUTH2_TEST_EXPECTED_OUTCOME

function Need([string]$Name, [string]$Value) {
    if ([string]::IsNullOrWhiteSpace($Value)) { throw "Missing required value: $Name" }
}
function B64Url([string]$Value) {
    $v = $Value.Replace("-", "+").Replace("_", "/")
    if (($v.Length % 4) -eq 2) { $v += "==" }
    elseif (($v.Length % 4) -eq 3) { $v += "=" }
    return [Convert]::FromBase64String($v)
}
function CheckStatus($Response, [int]$Expected, [string]$Name) {
    $actual = [int]$Response.StatusCode
    if ($actual -ne $Expected) { throw "$Name expected HTTP $Expected, received $actual. $($Response.Content)" }
    Write-Host "[PASS] $Name -> HTTP $actual" -ForegroundColor Green
}
function VerifyJwt([string]$Jwt, $Jwks) {
    $parts = $Jwt.Split(".")
    if ($parts.Length -ne 3) { throw "Malformed JWT." }
    $header = [Text.Encoding]::UTF8.GetString((B64Url $parts[0])) | ConvertFrom-Json
    if ($header.alg -ne "RS256") { throw "JWT algorithm is not RS256." }
    $key = $Jwks.keys | Where-Object { $_.kid -eq $header.kid -and $_.kty -eq "RSA" } | Select-Object -First 1
    if (-not $key) { throw "No RSA JWKS key matches token kid." }
    $rsa = [System.Security.Cryptography.RSA]::Create()
    try {
        $params = [System.Security.Cryptography.RSAParameters]@{ Modulus = (B64Url $key.n); Exponent = (B64Url $key.e) }
        $rsa.ImportParameters($params)
        $data = [Text.Encoding]::ASCII.GetBytes("$($parts[0]).$($parts[1])")
        if (-not $rsa.VerifyData($data, (B64Url $parts[2]), [System.Security.Cryptography.HashAlgorithmName]::SHA256, [System.Security.Cryptography.RSASignaturePadding]::Pkcs1)) {
            throw "JWT RS256 signature is invalid."
        }
    } finally { $rsa.Dispose() }
    return ([Text.Encoding]::UTF8.GetString((B64Url $parts[1])) | ConvertFrom-Json)
}
Need "MATCHING_OAUTH2_CLIENT_ID" $clientId
Need "MATCHING_OAUTH2_CLIENT_SECRET" $clientSecret
Need "OAUTH2_ISSUER" $issuer
Need "OAUTH2_TEST_REPAIR_REQUEST_ID" $RepairRequestId
Need "OAUTH2_TEST_PRODUCT_CATEGORY_ID" $ProductCategoryId
Need "OAUTH2_TEST_CITY" $City
Need "OAUTH2_TEST_STATE" $State

$tokenUri = "$($IdentityBaseUrl.TrimEnd('/'))/oauth2/token"
$jwksUri = "$($IdentityBaseUrl.TrimEnd('/'))/oauth2/jwks"
$basic = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(($clientId + ":" + $clientSecret)))
$tokenResponse = Invoke-WebRequest -Method Post -Uri $tokenUri -Headers @{ Authorization = "Basic $basic" } -ContentType "application/x-www-form-urlencoded" -Body "grant_type=client_credentials&scope=matching.read" -SkipHttpErrorCheck
CheckStatus $tokenResponse 200 "OAuth2 token issuance"
$token = ($tokenResponse.Content | ConvertFrom-Json).access_token
if ([string]::IsNullOrWhiteSpace($token)) { throw "Token response did not contain access_token." }

$jwksResponse = Invoke-WebRequest -Uri $jwksUri -SkipHttpErrorCheck
CheckStatus $jwksResponse 200 "JWKS endpoint"
$claims = VerifyJwt $token ($jwksResponse.Content | ConvertFrom-Json)
if ($claims.iss -ne $issuer) { throw "Issuer mismatch: $($claims.iss)" }
if (@($claims.aud) -notcontains $audience) { throw "Audience mismatch." }
if ([long]$claims.exp -le [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()) { throw "JWT is expired." }
if ($claims.scope -notmatch '(^|\s)matching\.read(\s|$)') { throw "JWT missing matching.read scope." }
Write-Host "[PASS] JWT signature, issuer, audience, expiry and scope" -ForegroundColor Green

$auth = @{ Authorization = "Bearer $token" }
$snapshotUri = "$($RepairRequestBaseUrl.TrimEnd('/'))/internal/v1/repair-requests/$RepairRequestId/matching-snapshot"
$snapshot = Invoke-WebRequest -Uri $snapshotUri -Headers $auth -SkipHttpErrorCheck
CheckStatus $snapshot 200 "Repair Request matching snapshot"

$query = @{ productCategoryId = $ProductCategoryId; city = $City; state = $State; availableAt = $AvailableAt }
if (-not [string]::IsNullOrWhiteSpace($PostalCode)) { $query.postalCode = $PostalCode }
$q = ($query.GetEnumerator() | ForEach-Object { "$([uri]::EscapeDataString($_.Key))=$([uri]::EscapeDataString([string]$_.Value))" }) -join "&"
$providerUri = "$($ProviderBaseUrl.TrimEnd('/'))/internal/v1/matching/providers?$q"
$provider = Invoke-WebRequest -Uri $providerUri -Headers $auth -SkipHttpErrorCheck
CheckStatus $provider 200 "Provider matching API"

$badBasic = [Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes(($clientId + ":deliberately-invalid-secret")))
$badClient = Invoke-WebRequest -Method Post -Uri $tokenUri -Headers @{ Authorization = "Basic $badBasic" } -ContentType "application/x-www-form-urlencoded" -Body "grant_type=client_credentials&scope=matching.read" -SkipHttpErrorCheck
CheckStatus $badClient 401 "Invalid client secret rejection"

$invalidAuth = @{ Authorization = "Bearer deliberately.invalid.token" }
$badSnapshot = Invoke-WebRequest -Uri $snapshotUri -Headers $invalidAuth -SkipHttpErrorCheck
CheckStatus $badSnapshot 401 "Invalid token rejected by Repair Request"
$badProvider = Invoke-WebRequest -Uri $providerUri -Headers $invalidAuth -SkipHttpErrorCheck
CheckStatus $badProvider 401 "Invalid token rejected by Provider"

if (-not [string]::IsNullOrWhiteSpace($customerJwt) -or
    -not [string]::IsNullOrWhiteSpace($expectedOutcome)) {
    Need "OAUTH2_TEST_CUSTOMER_JWT" $customerJwt
    Need "OAUTH2_TEST_EXPECTED_OUTCOME" $expectedOutcome
    if ($expectedOutcome -notin @("MATCHED", "NO_ELIGIBLE_PROVIDERS")) {
        throw "OAUTH2_TEST_EXPECTED_OUTCOME must be MATCHED or NO_ELIGIBLE_PROVIDERS."
    }

    $matchingResultUri = "$($MatchingBaseUrl.TrimEnd('/'))/api/v1/matching/repair-requests/$RepairRequestId"
    $customerAuth = @{ Authorization = "Bearer $customerJwt" }
    $deadline = [DateTimeOffset]::UtcNow.AddSeconds(30)
    do {
        $matchingResult = Invoke-WebRequest -Uri $matchingResultUri -Headers $customerAuth -SkipHttpErrorCheck
        if ([int]$matchingResult.StatusCode -eq 200) { break }
        if ([int]$matchingResult.StatusCode -ne 404) {
            CheckStatus $matchingResult 200 "Customer matching result"
        }
        if ([DateTimeOffset]::UtcNow -ge $deadline) {
            throw "Matching result was not available within 30 seconds. Confirm the readiness event was published and consumed."
        }
        Start-Sleep -Milliseconds 500
    } while ($true)

    CheckStatus $matchingResult 200 "Customer matching result"
    $result = $matchingResult.Content | ConvertFrom-Json
    if ($result.outcome -ne $expectedOutcome) {
        throw "Expected matching outcome '$expectedOutcome', received '$($result.outcome)'."
    }
    if ($result.repairRequestId -ne $RepairRequestId) {
        throw "Matching Service returned a result for a different repair request."
    }
    Write-Host "[PASS] Matching Service persisted the expected $expectedOutcome outcome" -ForegroundColor Green
} else {
    Write-Host "[SKIP] Matching outcome assertion; set OAUTH2_TEST_CUSTOMER_JWT and OAUTH2_TEST_EXPECTED_OUTCOME to verify MATCHED or NO_ELIGIBLE_PROVIDERS." -ForegroundColor Yellow
}

Write-Host "All configured OAuth2 runtime smoke checks passed." -ForegroundColor Green
Write-Host "Use a repair request already in READY_FOR_MATCHING state."

# Fetches and SHA-256 verifies OmniSense's built-in offline AI models into app/src/main/assets/models/.
# Models are excluded from Git because siglip_b16/text_model.onnx (105.8 MB) exceeds GitHub's 100 MB blob limit.
# Both models are permissively licensed (Apache-2.0 and MIT) and bundled directly into the built APK.

$ErrorActionPreference = "Stop"

$repoRoot = Split-Path -Parent $PSScriptRoot
$siglipDir = Join-Path $repoRoot "app\src\main\assets\models\siglip_b16"
$bgeDir = Join-Path $repoRoot "app\src\main\assets\models\bge_small"
New-Item -ItemType Directory -Force -Path $siglipDir, $bgeDir | Out-Null

function Get-VerifiedFile {
    param(
        [string]$Url,
        [string]$OutPath,
        [string]$ExpectedSha256
    )
    if (Test-Path $OutPath) {
        $existing = (Get-FileHash -Algorithm SHA256 -Path $OutPath).Hash.ToLowerInvariant()
        if ($existing -eq $ExpectedSha256) {
            Write-Host "OK (cached): $OutPath"
            return
        }
        Remove-Item -Force $OutPath
    }
    Write-Host "Downloading $Url -> $OutPath ..."
    Invoke-WebRequest -Uri $Url -OutFile $OutPath -UseBasicParsing
    $actual = (Get-FileHash -Algorithm SHA256 -Path $OutPath).Hash.ToLowerInvariant()
    if ($actual -ne $ExpectedSha256) {
        Remove-Item -Force $OutPath
        throw "SHA-256 mismatch for $OutPath. Expected $ExpectedSha256, got $actual"
    }
    Write-Host "Verified: $OutPath ($actual)"
}

# SigLIP Base Patch16 224 (google/siglip-base-patch16-224, Apache-2.0, quantized uint8 ONNX via Xenova)
Get-VerifiedFile `
    -Url "https://huggingface.co/Xenova/siglip-base-patch16-224/resolve/main/onnx/vision_model_uint8.onnx" `
    -OutPath (Join-Path $siglipDir "vision_model.onnx") `
    -ExpectedSha256 "ee55b2cf8a596650a2912b9e564ff4b50119228e19ae68d6fb93ca932fb782be"

Get-VerifiedFile `
    -Url "https://huggingface.co/Xenova/siglip-base-patch16-224/resolve/main/onnx/text_model_uint8.onnx" `
    -OutPath (Join-Path $siglipDir "text_model.onnx") `
    -ExpectedSha256 "b671f0b2147f4830ea60ec1094b41c3e0551b475f28a5d4b5fb91e6778109f86"

$tokJson = Join-Path $env:TEMP "omnisense_siglip_tokenizer.json"
$tsvOut = Join-Path $siglipDir "siglip_vocab.tsv"
$tsvExpected = "07aa6f9d76c3f171ba134ae4d4b12bbe13ea510d2aa4697a806a52d340dab99d"
if (-not (Test-Path $tsvOut) -or ((Get-FileHash -Algorithm SHA256 -Path $tsvOut).Hash.ToLowerInvariant() -ne $tsvExpected)) {
    Get-VerifiedFile `
        -Url "https://huggingface.co/Xenova/siglip-base-patch16-224/resolve/main/tokenizer.json" `
        -OutPath $tokJson `
        -ExpectedSha256 "4a17c975210be5abb75dc14506a29a8f147c419b2a19d988be24c6fa4f18e6b0"
    python -c "import json; tok=json.load(open(r'$tokJson',encoding='utf-8')); f=open(r'$tsvOut','w',encoding='utf-8',newline='\n'); [f.write(p.replace('\\','\\\\').replace('\t','\\t').replace('\n','\\n').replace('\r','\\r')+'\t'+repr(s)+'\n') for p,s in tok['model']['vocab']]; f.close()"
    if ($LASTEXITCODE -ne 0) { throw "Failed to convert tokenizer.json to siglip_vocab.tsv" }
    Remove-Item -Force $tokJson -ErrorAction SilentlyContinue
    $tsvActual = (Get-FileHash -Algorithm SHA256 -Path $tsvOut).Hash.ToLowerInvariant()
    if ($tsvActual -ne $tsvExpected) {
        Remove-Item -Force $tsvOut
        throw "SHA-256 mismatch for siglip_vocab.tsv: expected $tsvExpected, got $tsvActual"
    }
    Write-Host "Verified: $tsvOut ($tsvActual)"
} else {
    Write-Host "OK (cached): $tsvOut"
}

# BGE-small-en-v1.5 (BAAI/bge-small-en-v1.5, MIT, int8 ONNX via Xenova)
Get-VerifiedFile `
    -Url "https://huggingface.co/Xenova/bge-small-en-v1.5/resolve/main/onnx/model_int8.onnx" `
    -OutPath (Join-Path $bgeDir "model.onnx") `
    -ExpectedSha256 "bf64d05457cb391fa88d045faf5927a15ea36d96228ddf23ea970087afdc1197"

Get-VerifiedFile `
    -Url "https://huggingface.co/Xenova/bge-small-en-v1.5/resolve/main/vocab.txt" `
    -OutPath (Join-Path $bgeDir "vocab.txt") `
    -ExpectedSha256 "07eced375cec144d27c900241f3e339478dec958f92fddbc551f295c992038a3"

Write-Host "All bundled OmniSense models are ready and SHA-256 verified."

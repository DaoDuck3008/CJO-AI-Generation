#requires -Version 7
[CmdletBinding()]
param(
    [string] $ApiRoot = 'http://127.0.0.1:8085',
    [string[]] $CaseId,
    [long] $PromptVersionId,
    [string] $OutputDirectory = (Join-Path $PSScriptRoot ("evidence/{0:yyyyMMdd-HHmmss-fff}" -f (Get-Date)))
)

$ErrorActionPreference = 'Stop'
if ($PSBoundParameters.ContainsKey('PromptVersionId') -and $PromptVersionId -le 0) {
    throw 'PromptVersionId phải là số dương.'
}

function Get-NodeSpecs($nodeRequests) {
    $branches = @{}
    $pathById = @{}
    $specs = @{}

    foreach ($node in $nodeRequests) {
        $body = $node.body
        if ($null -eq $body.previousId) {
            $path = 'root'
        } else {
            $parent = $pathById[$body.previousId]
            if (!$parent) { throw 'Preview có node cha chưa được tham chiếu.' }
            $edge = if ($null -eq $body.previousCheck) { 'next' } elseif ($body.previousCheck) { 'true' } else { 'false' }
            $path = "$parent/$edge"
        }
        if ($pathById.ContainsKey($node.referenceId) -or $specs.ContainsKey($path)) {
            throw 'Preview có tham chiếu hoặc nhánh bị trùng.'
        }
        $pathById[$node.referenceId] = $path

        $configuration = switch ($body.type) {
            'SCHEDULED' {
                @{ startAtUtc = ([DateTimeOffset]$body.configuration.scheduled.startAt).ToUniversalTime().ToString('o') }
            }
            'WAIT_DURATION' {
                @{ amount = $body.configuration.waitDuration.amount; unit = $body.configuration.waitDuration.unit }
            }
            'CHECK_CONDITION' {
                $condition = $body.configuration.checkCondition
                $groups = @(foreach ($group in $condition.conditionGroups) {
                    $items = @($group.conditionItems | ForEach-Object {
                        [ordered]@{
                            cdpFieldId = $_.cdpFieldId
                            comparisonOperator = $_.comparisonOperator
                            cdpFieldValue = $_.cdpFieldValue
                        } | ConvertTo-Json -Compress -Depth 5
                    } | Sort-Object -CaseSensitive)
                    [ordered]@{ logicalOperator = $group.logicalOperator; conditionItems = $items } |
                        ConvertTo-Json -Compress -Depth 7
                })
                @{ logicalOperator = $condition.logicalOperator; conditionGroups = @($groups | Sort-Object -CaseSensitive) }
            }
            'CHECK_INTERACTION' {
                @{ action = $body.configuration.checkInteraction.action; status = $body.configuration.checkInteraction.status }
            }
            'EMAIL' {
                @{ connectorId = $body.connectorId; credentialId = $body.credentialId
                   emailTemplateId = $body.emailTemplateId; senderEmail = $body.configuration.email.senderEmail }
            }
            'ZNS' {
                $mappings = @($body.configuration.zns.fieldMappings | Sort-Object outputField | ForEach-Object {
                    [ordered]@{ outputField = $_.outputField; cdpFieldId = $_.cdpFieldId }
                })
                @{ connectorId = $body.connectorId; credentialId = $body.credentialId
                   znsTemplateId = $body.znsTemplateId; fieldMappings = $mappings }
            }
        }
        $sorted = [ordered]@{}
        foreach ($key in ($configuration.Keys | Sort-Object)) {
            $sorted[$key] = $configuration[$key]
        }
        $specs[$path] = @{ category = $body.category; type = $body.type; configuration = $sorted }
        $branches[$path] = $body.previousCheck
    }

    [ordered]@{
        nodes = @(
            foreach ($path in ($specs.Keys | Sort-Object)) {
                $node = $specs[$path]
                [ordered]@{
                    path = $path
                    category = $node.category
                    type = $node.type
                    previousCheck = $branches[$path]
                    configuration = $node.configuration
                }
            }
        )
    }
}

function Compare-Preview($expected, $draft) {
    $preview = $draft.preview
    if ($draft.status -eq 'FAILED') { return 'ERROR' }
    if ($preview.modelStatus -cne $expected.modelStatus) { return 'DIFFERENT' }
    if ($expected.modelStatus -ne 'GENERATED') {
        if ($draft.status -ceq $expected.modelStatus -and $preview.issue -and !$preview.nodeRequests) {
            return 'REVIEW_REASON'
        }
        return 'DIFFERENT'
    }

    if ($draft.status -notin 'READY_FOR_REVIEW', 'CONFIRMED' -or
        $preview.segmentKey -cne $expected.segmentKey -or
        $preview.activationRequest.activationTypeId -cne $expected.activationRequest.activationTypeId -or
        $preview.activationRequest.campaignId -cne $expected.activationRequest.campaignId -or
        $preview.activationRequest.hasDataSource -ne $false) {
        return 'DIFFERENT'
    }

    foreach ($node in $preview.nodeRequests) {
        if ($node.body.activationId -ne $draft.id -or $node.body.hasDataSource -ne $false) {
            return 'DIFFERENT'
        }
    }
    $actualShape = Get-NodeSpecs $preview.nodeRequests | ConvertTo-Json -Depth 12 -Compress
    $expectedShape = Get-NodeSpecs $expected.nodeRequests | ConvertTo-Json -Depth 12 -Compress
    if ($actualShape -ceq $expectedShape) { return 'STRUCTURE_MATCH' }
    return 'DIFFERENT'
}

$cases = @(Get-ChildItem (Join-Path $PSScriptRoot 'tests') -Filter '*.json' | Sort-Object Name |
    ForEach-Object { Get-Content -Raw -Encoding utf8 $_.FullName | ConvertFrom-Json })
if ($CaseId) {
    $unknown = @($CaseId | Where-Object { $_ -notin $cases.caseId })
    if ($unknown) { throw "Không tìm thấy ca: $($unknown -join ', ')" }
    $cases = @($cases | Where-Object { $_.caseId -in $CaseId })
}
New-Item -ItemType Directory -Path $OutputDirectory -Force | Out-Null
$uri = $ApiRoot.TrimEnd('/') + '/api/v1/cjo-drafts'

$rows = foreach ($case in $cases) {
    $draft = $null
    $draftId = $null
    $failure = $null
    $comparison = 'ERROR'

    try {
        if ($PSBoundParameters.ContainsKey('PromptVersionId')) {
            $case.input | Add-Member -NotePropertyName promptVersionId -NotePropertyValue $PromptVersionId -Force
        }
        $job = Invoke-RestMethod -Method Post -Uri $uri -TimeoutSec 8 -ContentType 'application/json; charset=utf-8' -Body ($case.input | ConvertTo-Json -Compress)
        $draftId = $job.id
        $deadline = [DateTimeOffset]::UtcNow.AddSeconds(80)
        do {
            $draft = Invoke-RestMethod -Uri "$uri/$draftId" -TimeoutSec 8
            if ($draft.status -notin 'PENDING', 'RUNNING') { break }
            Start-Sleep -Milliseconds 500
        } while ([DateTimeOffset]::UtcNow -lt $deadline)
        if ($draft.status -in 'PENDING', 'RUNNING') { throw 'Hết thời gian chờ bản nháp.' }
        $comparison = Compare-Preview $case.expected $draft
        $failure = $draft.error
    } catch {
        $failure = $_.Exception.Message
    }

    [ordered]@{
        caseId = $case.caseId
        input = $case.input
        expected = $case.expected
        actual = $draft
        comparison = $comparison
        error = $failure
    } | ConvertTo-Json -Depth 30 | Set-Content -Encoding utf8 (Join-Path $OutputDirectory "$($case.caseId).json")

    [pscustomobject]@{
        CaseId = $case.caseId
        DraftId = $draftId
        PromptVersionId = $draft.promptVersionId
        Model = $draft.preview.usage.model
        Expected = $case.expected.modelStatus
        Actual = $draft.preview.modelStatus
        JobStatus = $draft.status
        TotalTokens = $draft.preview.usage.totalTokens
        Comparison = $comparison
        Issue = if ($failure) { $failure } else { $draft.preview.issue }
    }
}

$rows | Export-Csv (Join-Path $OutputDirectory 'summary.csv') -Encoding utf8BOM -NoTypeInformation
$rows | Format-Table CaseId, Model, Expected, Actual, JobStatus, TotalTokens, Comparison -AutoSize
Write-Output "Bằng chứng: $OutputDirectory"

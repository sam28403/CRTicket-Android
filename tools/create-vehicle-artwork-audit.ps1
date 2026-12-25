param(
    [string]$CatalogPath = "$PSScriptRoot/../build/vehicle-audit-catalog.json",
    [string]$DetailsPath = "$PSScriptRoot/../build/vehicle-audit",
    [string]$ImagesPath = $DetailsPath,
    [string]$OutputRoot = "$PSScriptRoot/..",
    [string]$AuditDate = (Get-Date -Format 'yyyy-MM-dd')
)

$ErrorActionPreference = 'Stop'
$catalog = Get-Content -LiteralPath $CatalogPath -Raw | ConvertFrom-Json
$catalog = @($catalog | Where-Object name -NotIn @('700T', 'N700T', 'N700ST'))

function Get-DetailPath($Entry) {
    if (-not $Entry.href) { return $null }
    $name = if ($Entry.detailFile) { $Entry.detailFile }
        else { [IO.Path]::GetFileName($Entry.href.TrimEnd('/')) }
    if (-not $name -or $name -match '[/\\]' -or $name -in '.', '..') {
        throw "Invalid detail filename for $($Entry.name)"
    }
    Join-Path $DetailsPath $name
}

$rules = [System.Collections.Generic.List[object]]::new()

function Add-ArtworkRule {
    param([string]$Name, [string[]]$Prefixes, [string]$Numbers, [string]$Note = '')
    $entry = @($catalog | Where-Object name -EQ $Name)
    if ($entry.Count -ne 1) { throw "Ambiguous catalog entry: $Name" }
    $entry = $entry[0]
    $path = [uri]::new([uri]'https://www.china-emu.cn/', $entry.image).AbsolutePath
    $ranges = @($Numbers.Split(',') | ForEach-Object {
        $pair = $_.Split('-')
        ,@([int]$pair[0], [int]$pair[-1])
    })
    $rules.Add([ordered]@{
        model = $Name
        prefixes = $Prefixes
        numbers = $Numbers
        ranges = $ranges
        image = $path
        source = 'https://www.china-emu.cn' + $entry.href
        note = $Note
    })
}

Add-ArtworkRule 'CR450AF-J' @('CR450AF') '0201' '检测车原车号。'
Add-ArtworkRule 'CR450BF-J' @('CR450BF') '0501' '检测车原车号。'
Add-ArtworkRule 'CR400BF-J-0001' @('CR400BFJ') '0001'
Add-ArtworkRule 'CR400BF-J-0003' @('CR400BFJ') '0003'
Add-ArtworkRule 'CR200J3-B(跨国版)' @('CR200J', 'CR200JB', 'CR200J3B') '4004-4005'
Add-ArtworkRule 'CRH380A(港铁)' @('CRH380A') '0251-0259'
Add-ArtworkRule 'CRH1B(1E头型)' @('CRH1B') '1076-1080'
Add-ArtworkRule 'CRH1E(NG)' @('CRH1E') '1229-1233'
Add-ArtworkRule 'CRH2B(统型)' @('CRH2B') '2466-2472,4096-4105'
Add-ArtworkRule 'CRH2A(NG)' @('CRH2A') '2460'
Add-ArtworkRule 'CRH2E(NG高寒)' @('CRH2E') '2461'
Add-ArtworkRule 'CRH2E(NG)' @('CRH2E') '2462'
Add-ArtworkRule 'CRH2E(纵向)' @('CRH2E') '2463-2465'
Add-ArtworkRule 'CRH5G(技术提升型)' @('CRH5G') '5218-5229'
Add-ArtworkRule 'CRH6A(中期)' @('CRH6A') '0414-0417,0420-0429,0436-0439,0611-0623'
Add-ArtworkRule 'CRH6A(后期)' @('CRH6A') '0624-0643'
Add-ArtworkRule 'CRH6A(舒适版)' @('CRH6A') '4132-4137,4502-4509'
Add-ArtworkRule 'CRH6A(智能版)' @('CRH6A') '0216-0218'
Add-ArtworkRule 'CRH6A-A(智能版)' @('CRH6AA') '0212-0215,0644-0648,0652-0666' `
    '详情明确 0210 现为 0212。0219 在不同版本中重复出现，保留默认图。'
Add-ArtworkRule 'CRH6F-A(智能版)' @('CRH6FA') '0667-0673'
Add-ArtworkRule 'CRH6A-A(2.0)' @('CRH6AA') '0220-0229,0233-0234,0901-0912' `
    '广东城际按交付号 0901～0912 匹配，不套用原计划号 0674～0685。'
Add-ArtworkRule 'CRH6F-A(2.0)' @('CRH6FA') '0913-0919'
Add-ArtworkRule 'CRH6F(2.0)' @('CRH6F') '0230-0232'
Add-ArtworkRule 'CR200J1-B' @('CR200J', 'CR200J1B') '2048-2084'
Add-ArtworkRule 'CR200J2-B' @('CR200J', 'CR200J2B') '3005-3007,4006-4008'
Add-ArtworkRule 'CR200J3-B' @('CR200J', 'CR200J3B') '1049-1086,1093-1110'
Add-ArtworkRule 'CR400BF-A(纵向卧铺)' @('CR400BFA') '0306'
Add-ArtworkRule 'CJ6(样车)' @('CJ6') '0701-0702'

Add-ArtworkRule 'CR200J1-B(长编组)' @('CR200J') '9901' '与 CR200J3-B 长编组使用同图。'
Add-ArtworkRule 'CR200J1-C' @('CR200J') '2085-2127'
Add-ArtworkRule 'CR200J1-C(18编组)' @('CR200J') '6022-6075'
Add-ArtworkRule 'CR200J1-D' @('CR200J') '2801-2838'
Add-ArtworkRule 'CR200J3-C' @('CR200J') '1087-1092,1111-1144'
Add-ArtworkRule 'CR200J3-C(18编组)' @('CR200J') '0501-0504,5019-5045,5054-5074'
Add-ArtworkRule 'CR200J3-C(19编组)' @('CR200J') '5046-5053,5075-5079'
Add-ArtworkRule 'CR200J1-J' @('CR200J') '9201'
Add-ArtworkRule 'CR200J3-J' @('CR200J') '9101-9103'
Add-ArtworkRule 'NZJ1-0001 庐山号' @('NZJ1') '0001'
Add-ArtworkRule 'NZJ1-0002 集通' @('NZJ1') '0002'
Add-ArtworkRule 'NZJ1-7001新曙光' @('NZJ1') '7001'
Add-ArtworkRule 'NZJ2金轮号(单层)' @('NZJ2') '0006-0008'
Add-ArtworkRule 'NZJ2金轮号(双层)' @('NZJ2') '0009'
Add-ArtworkRule 'NYJ1(SFD01) 九江号 (SFD01)' @('NYJ1') '4001-4002'
Add-ArtworkRule 'NYJ1(SFD03) 北亚号 (SFD03)' @('NYJ1') '4003-4006'
Add-ArtworkRule 'NYJ1(SFD07) 晋龙号 (SFD07)' @('NYJ1') '4008-4009'
Add-ArtworkRule 'NYJ1(SFD09) 北海号 (SFD09)' @('NYJ1') '4011'
Add-ArtworkRule 'NYJ1(SFD12) 包神号 (SFD12)' @('NYJ1') '4012,4016'

$hashes = @{}
$audit = @($catalog | ForEach-Object {
    $entry = $_
    $source = if ($entry.href) { 'https://www.china-emu.cn' + $entry.href } else { '' }
    $file = if ($entry.href) {
        Get-DetailPath $entry
    } else { '' }
    $ranges = if ($file -and (Test-Path -LiteralPath $file)) {
        $html = Get-Content -LiteralPath $file -Raw
        @([regex]::Matches($html, '<div class="model-box-word" title="([^"]*)"') |
            ForEach-Object { [System.Net.WebUtility]::HtmlDecode($_.Groups[1].Value) }) -join '; '
    } else { '' }
    $image = [uri]::new([uri]'https://www.china-emu.cn/', $entry.image).AbsolutePath
    $fileName = [IO.Path]::GetFileName($image)
    if ($fileName -ne 'none.png' -and -not $hashes.ContainsKey($image)) {
        $local = Join-Path $ImagesPath $fileName
        $hashes[$image] = (Get-FileHash -LiteralPath $local -Algorithm SHA256).Hash
    }
    [pscustomobject]@{
        model = $entry.name
        image = $image
        sha256 = $hashes[$image]
        source = $source
        numberEvidence = $ranges
        decision = if ($fileName -eq 'none.png') { '无专属图，回退到默认图或图标' }
            elseif ($entry.name -in $rules.model) { '按车号匹配' }
            elseif (-not $entry.href) { '无详情链接，保持默认' }
            elseif (-not $ranges) { '未列明确号段，保持默认' }
            else { '已核对，保持默认或既有规则' }
    }
})
$missing = @($catalog | Where-Object {
    $_.href -and -not (Test-Path -LiteralPath (Get-DetailPath $_))
})
if ($missing.Count) { throw "Still missing $($missing.Count) linked details" }
[ordered]@{ rules = @($rules) } | ConvertTo-Json -Depth 6 |
    Set-Content -LiteralPath "$OutputRoot/app/src/main/assets/vehicle-artwork-overrides.json" -Encoding utf8
$audit | Export-Csv -LiteralPath "$OutputRoot/docs/vehicle-artwork-audit.csv" -NoTypeInformation -Encoding utf8
$lines = [System.Collections.Generic.List[string]]::new()
$lines.Add("# 车辆车头图片核对清单（$AuditDate）")
$lines.Add('')
$linked = @($catalog | Where-Object href)
$unique = @($linked.href | Sort-Object -Unique)
$lines.Add("排除台湾高铁后共 $($catalog.Count) 个条目，$($linked.Count) 个带详情链接，对应 $($unique.Count) 个不同详情页，均已读取。其余 $($catalog.Count - $linked.Count) 个无详情链接。")
$lines.Add('只新增车号明确、无需推断改号或改造关系的匹配。其他使用默认版本。胶囊颜色规则保持不变。')
$lines.Add("完整逐项记录见 [vehicle-artwork-audit.csv](vehicle-artwork-audit.csv)。本次保存 $($hashes.Count) 个图片地址的 SHA-256 校验值，供后续比对同址图片变更。")
$lines.Add('')
$lines.Add("## 按完整车号或号段选图的 $($rules.Count) 组规则")
$lines.Add('')
$lines.Add('| 车号前缀 | 车号／闭合号段 | 使用的版本与依据 | 备注 |')
$lines.Add('|---|---|---|---|')
foreach ($rule in $rules) {
    $lines.Add("| $($rule.prefixes -join ' / ') | $($rule.numbers) | [$($rule.model)]($($rule.source)) | $($rule.note) |")
}
$lines.Add('')
$lines.Add('## 保留默认版本的重点条目')
$lines.Add('')
$lines.Add('- CR400AF 0207~0208、CR400BF 0305/0503/0507：样车后续涂装已改为量产版本。')
$lines.Add('- CR300AF 0001/0003/0004、CR300BF 0002/0005/0006：详情说明已改造或改为量产涂装。')
$lines.Add('- CR200J 1001/2001/3001/4001 及长编组样车：动力车交换、历史编号和重复编号关系复杂。')
$lines.Add('- CR400BF 0031、CR400BF-G 0051 及原公务车：涉及改造或改型，不推断其历史外观。')
$lines.Add('- CRH3A 城际版 0302/0502：涉及 CJ1 与 CRH3A 更名／改号，保持原默认图。')
$lines.Add('- CRH3A-A 0510：样车后续更改涂装，保持默认图。')
$lines.Add('- CRH6A-A 0219 同时见于智能版和 2.0 版，0674～0685 为原计划号，不推断实际涂装。')
$lines.Add('- CRH2H、双层 CR400BF-Z 等：缺少完整闭合号段。')
$lines.Add('- CR220J 样车：更换动力车、返厂修改涂装，保持默认图。')
$lines.Add('- NYJ1 4007/4010：SFD06/SFD08/SFD15 多个版本重复使用，保持默认图。')
$lines.Add('- 同一车型各阶段使用相同图标的条目（如 CRH380AL 各阶段），不建立冗余号段规则。')
$lines.Add('')
$lines.Add('## 车型默认图与特别涂装')
$lines.Add('')
$lines.Add('- CR200J 默认 CR200J1-A；CR200JC 默认 CR200J1-C。')
$lines.Add('- CR400BFZ0524 仍使用亚运版，CR400BFC5162 仍使用冬奥版。')
$lines.Add('- CR450AF、CR450BF 默认使用量产图，检测车按 J 字头或原车号识别。CR400AF-EX 使用目录指定的 CR400AF-C 图。')
$lines | Set-Content -LiteralPath "$OutputRoot/docs/vehicle-artwork-audit.md" -Encoding utf8
Write-Output "Checked $($audit.Count) entries; wrote $($rules.Count) explicit rules and the full audit."

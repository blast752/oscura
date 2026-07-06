# Rebuilds Oscura's detection lexicons (app/src/main/assets/lexicons/) from their
# openly licensed sources. Run it whenever the upstream datasets improve:
#
#   powershell -ExecutionPolicy Bypass -File tools/build-lexicons.ps1
#
# Sources (see DATA_SOURCES.md for licenses and attribution):
#   - napolux/paroleitaliane (MIT): given names, surnames, common-word list
#   - ISTAT, "Elenco dei comuni italiani" (CC BY 3.0 IT): municipalities, provinces, regions
#
# The script is pure ASCII on purpose: Windows PowerShell 5.1 reads unmarked .ps1
# files as ANSI, so accented literals would silently corrupt.

$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12

$repoRoot = Split-Path $PSScriptRoot -Parent
$outDir = Join-Path $repoRoot "app\src\main\assets\lexicons"
$work = Join-Path ([IO.Path]::GetTempPath()) "oscura-lexicons"
New-Item -ItemType Directory -Force $outDir | Out-Null
New-Item -ItemType Directory -Force $work | Out-Null
$today = Get-Date -Format "yyyy-MM-dd"

# --- download sources -------------------------------------------------------
$sources = @{
    "nomi.txt"     = "https://raw.githubusercontent.com/napolux/paroleitaliane/master/paroleitaliane/9000_nomi_propri.txt"
    "cognomi.txt"  = "https://raw.githubusercontent.com/napolux/paroleitaliane/master/paroleitaliane/lista_38000_cognomi.txt"
    "parole.txt"   = "https://raw.githubusercontent.com/napolux/paroleitaliane/master/paroleitaliane/60000_parole_italiane.txt"
    "comuni.csv"   = "https://www.istat.it/storage/codici-unita-amministrative/Elenco-comuni-italiani.csv"
}
foreach ($name in $sources.Keys) {
    $target = Join-Path $work $name
    if (-not (Test-Path $target)) {
        Write-Host "scarico $name..."
        Invoke-WebRequest -Uri $sources[$name] -OutFile $target -UseBasicParsing
    }
}

# --- canonical form: lowercase, diacritics folded (mirrors Canon in Lexicon.kt) ---
$accentMap = @{}
$fold = @{
    'a' = 0xE0,0xE1,0xE2,0xE3,0xE4,0xE5
    'e' = 0xE8,0xE9,0xEA,0xEB
    'i' = 0xEC,0xED,0xEE,0xEF
    'o' = 0xF2,0xF3,0xF4,0xF5,0xF6,0xF8
    'u' = 0xF9,0xFA,0xFB,0xFC
    'c' = ,0xE7
    'n' = ,0xF1
    'y' = 0xFD,0xFF
    's' = ,0x161
    'z' = ,0x17E
    "'" = ,0x2019
}
foreach ($k in $fold.Keys) { foreach ($cp in $fold[$k]) { $accentMap[[char]$cp] = $k } }
function Canon([string]$s) {
    $sb = [System.Text.StringBuilder]::new($s.Length)
    foreach ($ch in $s.ToLowerInvariant().Trim().ToCharArray()) {
        if ($accentMap.ContainsKey($ch)) { [void]$sb.Append([string]$accentMap[$ch]) } else { [void]$sb.Append($ch) }
    }
    $sb.ToString()
}
function WriteLexicon([string]$name, [System.Collections.Generic.IEnumerable[string]]$entries, [string]$sourceNote) {
    $sorted = [System.Linq.Enumerable]::ToArray(
        [System.Linq.Enumerable]::OrderBy($entries, [Func[string,string]]{ param($x) $x }, [System.StringComparer]::Ordinal))
    $header = @(
        "# Oscura lexicon: $name",
        "# $sourceNote",
        "# Formato: una voce per riga, minuscolo, senza diacritici. Le righe '#' sono ignorate.",
        "# Voci: $($sorted.Count) - generato il $today (tools/build-lexicons.ps1)"
    )
    $path = Join-Path $outDir "$name.txt"
    [System.IO.File]::WriteAllLines($path, [string[]]($header + $sorted), [System.Text.UTF8Encoding]::new($false))
    Write-Host ("{0,-12} {1,6} voci" -f $name, $sorted.Count)
}

$token = "^[a-z][a-z']{1,29}$"

# --- load raw datasets -------------------------------------------------------
$rawNames    = [System.IO.File]::ReadAllLines((Join-Path $work "nomi.txt"))
$rawSurnames = [System.IO.File]::ReadAllLines((Join-Path $work "cognomi.txt"))
$rawWords    = [System.IO.File]::ReadAllLines((Join-Path $work "parole.txt"))

$words = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($w in $rawWords) { $c = Canon $w; if ($c -match $token) { [void]$words.Add($c) } }

# Common foreign given names frequently found in Italian documents.
$foreignNames = @(
    'ahmed','mohamed','mohammed','muhammad','fatima','aisha','omar','youssef','yousef','karim','samir','leila','layla',
    'amira','hassan','hussein','mustafa','ibrahim','khalid','rachid','yasmine','yasmin','zainab','khadija','amina',
    'ivan','igor','olga','natasha','svetlana','tatiana','sergei','sergey','dmitri','dmitry','vladimir','andrei','andrey',
    'oksana','yulia','anastasia','ekaterina','boris','mikhail','nikolai','pavel','ruslan','artem','maksim',
    'alexander','alexandra','andrew','anthony','brian','charles','christopher','daniel','deborah','dennis','edward',
    'emily','ethan','george','hannah','harry','henry','jack','james','jane','jason','jennifer','jessica','john',
    'jonathan','joseph','joshua','karen','kevin','kimberly','liam','lisa','margaret','mark','mary','matthew','megan',
    'michael','michelle','nancy','nathan','nicole','noah','oliver','olivia','patricia','patrick','paul','peter',
    'rachel','rebecca','richard','robert','ronald','ryan','samantha','sarah','scott','sharon','stephen','steven',
    'susan','thomas','timothy','tyler','william',
    'juan','jose','carlos','luis','pedro','miguel','javier','pablo','francisco','alejandro','fernando','ricardo',
    'carmen','pilar','dolores','ines','lucia','marta','paula','raquel','joao','tiago','mariana','camila','felipe',
    'gustavo','rodrigo','fernanda','juliana','eduardo','rafaela',
    'stefan','andrzej','piotr','katarzyna','agnieszka','magdalena','wojciech','krzysztof','marek','tomasz','pawel',
    'jan','jana','petra','zoran','dragan','milos','nikola','jovan','marko','matej','andrej','luka',
    'gheorghe','vasile','mihai','andreea','ioana','florin','alina','oana','radu','bogdan','catalin','ionut','marius',
    'priya','sanjay','amit','deepak','ravi','rahul','anil','sunil','vijay','arjun','kiran',
    'yuki','hiroshi','kenji','akira','takeshi','haruto','mei','xin','jing','wei','hui','ying','feng',
    'nguyen','thi','van','minh','anh','duc','hong','quang'
)

# Names/surnames that are also brands, institutions or geography: never redacted alone.
$curatedAmbiguous = @(
    'ferrari','lamborghini','maserati','bugatti','lancia','pagani','piaggio','ducati','benelli','beretta',
    'barilla','ferrero','lavazza','armani','versace','prada','gucci','benetton','pirelli','brembo','olivetti',
    'generali','mediolanum','romeo','mercedes','carrefour','esselunga','conad','coop',
    'italia','europa','america','africa','asia','oceania','francia','germania','spagna','portogallo','inghilterra',
    'scozia','irlanda','olanda','belgio','svizzera','austria','grecia','turchia','russia','ucraina','polonia',
    'romania','bulgaria','ungheria','croazia','serbia','slovenia','slovacchia','albania','norvegia','svezia',
    'finlandia','danimarca','islanda','cina','giappone','india','brasile','argentina','messico','canada','australia',
    'egitto','marocco','tunisia','algeria','libia','nigeria','senegal','ghana','etiopia','somalia','kenya','congo',
    'gennaio','febbraio','marzo','aprile','maggio','giugno','luglio','agosto','settembre','ottobre','novembre',
    'dicembre','lunedi','martedi','mercoledi','giovedi','venerdi','sabato','domenica','natale','pasqua'
)

# --- first names --------------------------------------------------------------
$firstNames = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($n in ($rawNames + $foreignNames)) {
    $c = Canon $n
    if ($c -match $token -and -not $c.StartsWith('#')) { [void]$firstNames.Add($c) }
}

# --- surnames -------------------------------------------------------------------
$surnames = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($s in $rawSurnames) {
    $c = Canon $s
    if ($c.StartsWith('#') -or $c -match '\s') { continue }   # particles live in the engine
    if ($c -match $token) { [void]$surnames.Add($c) }
}

# --- places (ISTAT: comuni + province + regioni) ---------------------------------
$ansi = [System.Text.Encoding]::GetEncoding(1252)
$istat = [System.IO.File]::ReadAllLines((Join-Path $work "comuni.csv"), $ansi)
$places = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
$placeToken = "^[a-z][a-z' .\-]{1,59}$"
$particleStrip = "\b(di|del|della|delle|dei|degli|nell'|nel|nella|in|sul|sulla|sullo|sui|su|al|allo|alla|a|d'|de|la|lo|le)\b"
function AddPlace([string]$name) {
    if ([string]::IsNullOrWhiteSpace($name)) { return }
    foreach ($variant in ($name -split '/')) {           # bilingual names ("Bozen/Bolzano")
        $c = (Canon $variant) -replace '\s+', ' '
        $c = $c.Trim(' ', '-')
        if ($c.Length -lt 2 -or $c -notmatch $placeToken) { continue }
        [void]$places.Add($c)
        # Colloquial variant without joining particles: "reggio nell'emilia" -> "reggio emilia".
        $stripped = ((($c -replace $particleStrip, ' ') -replace '\s+', ' ')).Trim()
        if ($stripped.Length -ge 4 -and $stripped -ne $c -and $stripped -match $placeToken) { [void]$places.Add($stripped) }
    }
}
$dataRows = 0
foreach ($line in $istat) {
    $f = $line -split ';'
    if ($f.Count -lt 20 -or $f[6] -like '*Denominazione*') { continue }
    $dataRows++
    AddPlace $f[6]    # denominazione in italiano
    AddPlace $f[7]    # denominazione in altra lingua
    AddPlace $f[10]   # regione
    AddPlace $f[11]   # unita territoriale sovracomunale (provincia)
}
Write-Host "righe ISTAT: $dataRows"

# --- ambiguous: names that are also ordinary words, places or curated terms ------
$singleTokenPlaces = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($p in $places) { if ($p -notmatch '[\s.\-]') { [void]$singleTokenPlaces.Add($p) } }

$ambiguous = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::Ordinal)
foreach ($set in @($firstNames, $surnames)) {
    foreach ($n in $set) {
        if ($words.Contains($n) -or $singleTokenPlaces.Contains($n) -or $curatedAmbiguous -contains $n) { [void]$ambiguous.Add($n) }
    }
}

# --- write assets ------------------------------------------------------------------
WriteLexicon 'first_names' $firstNames 'Fonti: napolux/paroleitaliane (MIT) + lista curata Oscura. Nomi di battesimo.'
WriteLexicon 'surnames'    $surnames    'Fonte: napolux/paroleitaliane (MIT). Cognomi.'
WriteLexicon 'places'      $places      'Fonte: ISTAT, Elenco comuni italiani (CC BY 3.0 IT) - comuni, province, regioni.'
WriteLexicon 'ambiguous'   $ambiguous   'Derivato: nomi/cognomi che sono anche parole comuni, toponimi o marchi. Mai oscurati da soli.'

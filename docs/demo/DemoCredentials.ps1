# Windows PowerShell 5.1. No database access.
[CmdletBinding()]
param(
    [Parameter(Mandatory,ParameterSetName='Prepare')][switch]$Prepare,
    [Parameter(Mandatory,ParameterSetName='Session')][switch]$Session
)
$ErrorActionPreference = 'Stop'
[Environment]::SetEnvironmentVariable('CRA_DEMO_BCRYPT_JSON',$null,'Process')
$folder = Join-Path $env:LOCALAPPDATA 'CRA-Demo'
$file = Join-Path $folder 'comptes-demo.txt'
if ($Prepare -and (Test-Path -LiteralPath $file)) { throw 'Fichier existant. Aucun remplacement.' }
if ($Session -and !(Test-Path -LiteralPath $file -PathType Leaf)) { throw 'Preparation locale requise.' }

$repo = Join-Path $HOME '.m2\repository'
$crypto = Join-Path $repo 'org\springframework\security\spring-security-crypto\7.1.2\spring-security-crypto-7.1.2.jar'
$logging = Join-Path $repo 'commons-logging\commons-logging\1.3.6\commons-logging-1.3.6.jar'
if (!(Test-Path $crypto) -or !(Test-Path $logging)) { throw 'Dependances Maven locales introuvables.' }
$java = (Get-Command java.exe -CommandType Application | Select-Object -First 1).Source
# JDK source-file mode. Only the generator code goes to the temporary file.
$source = Join-Path ([IO.Path]::GetTempPath()) ("CraDemo-" + [guid]::NewGuid() + ".java")
$program = @'
import java.nio.file.*;
import java.util.*;
import java.util.regex.Pattern;
import java.security.SecureRandom;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class CraDemo {
    public static void main(String[] args) throws Exception {
        var random = new SecureRandom();
        var encoder = new BCryptPasswordEncoder(12);
        var seen = new HashSet<String>();
        Path profiles = Path.of(args[0]);
        Path file = Path.of(args[1]);
        boolean prepare = args[2].equals("prepare");
        var names = new TreeMap<String,String>();
        var pattern = Pattern.compile("^\\s*\\('([AMC][0-9]{2})', '([^']+)', '([^']+)',");
        for (String line : Files.readAllLines(profiles)) {
            var match = pattern.matcher(line);
            if (match.find()) names.put(match.group(1), match.group(2) + " " + match.group(3));
        }
        if (names.size() != 26) throw new IllegalStateException();
        String header = "Code utilisateur | Nom | Email | Mot de passe";
        var rows = new ArrayList<String>();
        rows.add(header);
        var hashes = new StringJoiner(",", "{", "}");
        var saved = prepare ? List.<String>of() : Files.readAllLines(file);
        if (!prepare && (saved.size()!=27 || !saved.get(0).equals(header))) throw new IllegalStateException();
        for (var entry : names.entrySet()) {
            String code = entry.getKey();
            String prefix = code + " | " + entry.getValue() + " | " + code.toLowerCase(Locale.ROOT) + "@nova.example | ";
            String password;
            if (prepare) {
                byte[] bytes = new byte[18];
                random.nextBytes(bytes);
                password = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            } else {
                String row = saved.get(rows.size());
                if (!row.startsWith(prefix)) throw new IllegalStateException();
                password = row.substring(prefix.length());
            }
            if (!password.matches("[A-Za-z0-9_-]{24}") || !seen.add(password)) throw new IllegalStateException();
            String hash = encoder.encode(password);
            if (!hash.startsWith("$2a$12$") || !encoder.matches(password, hash)) throw new IllegalStateException();
            rows.add(prefix + password);
            hashes.add("\"" + code + "\":\"" + hash + "\"");
        }
        if (prepare) {
            Files.createDirectories(file.getParent());
            Files.write(file, rows, StandardOpenOption.CREATE_NEW);
            if (!Files.readAllLines(file).equals(rows)) throw new IllegalStateException();
        } else {
            System.out.print(hashes);
        }
    }
}
'@
$mode = if ($Prepare) { 'prepare' } else { 'session' }
$profiles = Join-Path $PSScriptRoot '00_load_demo.sql'
$process = New-Object System.Diagnostics.Process
try {
    [IO.File]::WriteAllText($source, $program, [Text.Encoding]::ASCII)
    $process.StartInfo.FileName = $java
    $process.StartInfo.Arguments = "-cp ""$crypto;$logging"" ""$source"" ""$profiles"" ""$file"" $mode"
    $process.StartInfo.UseShellExecute = $false
    $process.StartInfo.CreateNoWindow = $true
    $process.StartInfo.RedirectStandardOutput = $true
    $process.StartInfo.RedirectStandardError = $true
    [void]$process.Start()
    $errors = $process.StandardError.ReadToEndAsync()
    $output = $process.StandardOutput.ReadToEnd()
    $process.WaitForExit()
    if ($process.ExitCode -ne 0) { throw 'Echec Java. Verifier JDK 21, profils et fichier local.' }
    if ($Session) { $env:CRA_DEMO_BCRYPT_JSON = $output }
    Write-Host "26 comptes verifies (BCrypt 12), mode $mode. Aucun chargement SQL."
} finally {
    $process.Dispose()
    [IO.File]::Delete($source)
}

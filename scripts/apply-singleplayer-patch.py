#!/usr/bin/env python3
"""Apply the reviewed single-player overlay to the pinned LyoCrystal source tree."""
from pathlib import Path
import sys

ROOT = Path(sys.argv[1] if len(sys.argv) > 1 else "upstream")

def edit(relative, replacements):
    path = ROOT / relative
    if not path.is_file():
        raise SystemExit(f"Required upstream file missing: {relative}")
    text = path.read_text(encoding="utf-8-sig")
    for old, new, label in replacements:
        count = text.count(old)
        if count != 1:
            raise SystemExit(f"{relative}: expected one anchor for {label}, found {count}")
        text = text.replace(old, new, 1)
    path.write_text(text, encoding="utf-8")

# New files are automatically compiled by the existing Maui/**/*.cs and MirNetwork/**/*.cs globs.
def write_new(relative, content):
    path = ROOT / relative
    path.parent.mkdir(parents=True, exist_ok=True)
    if path.exists():
        existing = path.read_text(encoding="utf-8")
        if existing == content:
            return
        raise SystemExit(f"Refusing to overwrite existing upstream file: {relative}")
    path.write_text(content, encoding="utf-8")

android_path = r'''using System;
using System.IO;
using System.Linq;

#if REAL_ANDROID
using Android.App;
#endif

namespace MonoShare.Maui;

/// <summary>
/// Resolves the user's existing mir2 resource directory without requesting broad storage access.
/// The shared-storage path is tried first; app-private locations are fallbacks.
/// </summary>
public static class AndroidResourcePath
{
    private static string? _root;

    public static string Root => _root ??= ResolveRoot("/storage/emulated/0/mir2");

    public static void Configure(string? preferredRoot)
    {
        _root = ResolveRoot(preferredRoot);
    }

    public static string ResolveRoot(string? preferredRoot)
    {
        string appExternal = string.Empty;
        string appData = string.Empty;
#if REAL_ANDROID
        try
        {
            appExternal = Application.Context.GetExternalFilesDir(null)?.AbsolutePath ?? string.Empty;
        }
        catch { }
#endif
        try
        {
            appData = Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData);
        }
        catch { }

        string[] candidates =
        {
            preferredRoot ?? string.Empty,
            "/storage/emulated/0/mir2",
            "/mir2",
            string.IsNullOrWhiteSpace(appExternal) ? string.Empty : Path.Combine(appExternal, "mir2"),
            string.IsNullOrWhiteSpace(appData) ? string.Empty : Path.Combine(appData, "mir2"),
            Path.Combine(AppContext.BaseDirectory, "mir2"),
        };

        foreach (string candidate in candidates)
        {
            if (string.IsNullOrWhiteSpace(candidate)) continue;
            try
            {
                if (Directory.Exists(Path.Combine(candidate, "Data")) ||
                    File.Exists(Path.Combine(candidate, "Data", "ChrSel.Lib")))
                    return Path.GetFullPath(candidate);
            }
            catch { }
        }

        // No user resources were found. Prefer an app-private writable directory rather than
        // creating a public directory that scoped storage may reject.
        for (int i = 3; i < candidates.Length; i++)
        {
            if (string.IsNullOrWhiteSpace(candidates[i])) continue;
            try
            {
                Directory.CreateDirectory(candidates[i]);
                return Path.GetFullPath(candidates[i]);
            }
            catch { }
        }

        return Path.GetFullPath(string.IsNullOrWhiteSpace(preferredRoot)
            ? "/storage/emulated/0/mir2"
            : preferredRoot);
    }

    public static string ResolveData(string relative) =>
        Path.Combine(Root, "Data", Normalize(relative));

    public static string ResolveMap(string relative) =>
        Path.Combine(Root, "Map", Normalize(relative));

    public static string ResolveSound(string relative) =>
        Path.Combine(Root, "Sound", Normalize(relative));

    private static string Normalize(string value)
    {
        value = (value ?? string.Empty).Replace('\\', Path.DirectorySeparatorChar);
        return value.TrimStart(Path.DirectorySeparatorChar, Path.AltDirectorySeparatorChar);
    }

    public static string FindFirstMapFileName()
    {
        try
        {
            string mapRoot = Path.Combine(Root, "Map");
            if (!Directory.Exists(mapRoot)) return string.Empty;

            string? first = Directory.GetFiles(mapRoot, "*.map", SearchOption.AllDirectories)
                .OrderBy(x => x, StringComparer.OrdinalIgnoreCase)
                .FirstOrDefault();
            if (string.IsNullOrWhiteSpace(first)) return string.Empty;

            string relative = Path.GetRelativePath(mapRoot, first);
            return Path.ChangeExtension(relative, null)?.Replace('\\', '/') ?? string.Empty;
        }
        catch
        {
            return string.Empty;
        }
    }
}
'''

account_store = r'''using System;
using System.Collections.Generic;
using System.Linq;

namespace MonoShare.MirNetwork;

internal sealed class LocalAccountStore
{
    private sealed class Account
    {
        public string Id = string.Empty;
        public string Password = string.Empty;
        public readonly List<SelectInfo> Characters = new();
    }

    private readonly Dictionary<string, Account> _accounts =
        new(StringComparer.OrdinalIgnoreCase);

    private Account? _current;
    private int _nextCharacterId = 1;

    public bool Register(string id, string password, out byte result)
    {
        id = (id ?? string.Empty).Trim();
        password ??= string.Empty;

        if (string.IsNullOrWhiteSpace(id)) { result = 1; return false; }
        if (string.IsNullOrWhiteSpace(password)) { result = 2; return false; }
        if (_accounts.ContainsKey(id)) { result = 7; return false; }

        _accounts[id] = new Account { Id = id, Password = password };
        result = 8;
        return true;
    }

    public bool Login(string id, string password, out List<SelectInfo> characters, out byte result)
    {
        characters = new List<SelectInfo>();
        if (!_accounts.TryGetValue((id ?? string.Empty).Trim(), out Account? account))
        {
            result = 3;
            return false;
        }

        if (!string.Equals(account.Password, password ?? string.Empty, StringComparison.Ordinal))
        {
            result = 4;
            return false;
        }

        _current = account;
        characters = account.Characters.Select(Clone).ToList();
        result = 0;
        return true;
    }

    public SelectInfo? CreateCharacter(string name, MirGender gender, MirClass @class, out byte result)
    {
        result = 0;
        if (_current == null) { result = 1; return null; }

        name = (name ?? string.Empty).Trim();
        if (string.IsNullOrWhiteSpace(name)) { result = 1; return null; }
        if (_current.Characters.Count >= Globals.MaxCharacterCount) { result = 4; return null; }
        if (_current.Characters.Any(c => string.Equals(c.Name, name, StringComparison.OrdinalIgnoreCase)))
        {
            result = 5;
            return null;
        }

        var info = new SelectInfo
        {
            Index = _nextCharacterId++,
            Name = name,
            Level = 1,
            Class = @class,
            Gender = gender,
            LastAccess = DateTime.Now,
        };

        _current.Characters.Insert(0, info);
        return Clone(info);
    }

    public SelectInfo? FindCharacter(int index) =>
        _current?.Characters.FirstOrDefault(c => c.Index == index);

    private static SelectInfo Clone(SelectInfo value) => new()
    {
        Index = value.Index,
        Name = value.Name,
        Level = value.Level,
        Class = value.Class,
        Gender = value.Gender,
        LastAccess = value.LastAccess,
    };
}
'''

simulator = r'''using System;
using System.Drawing;
using System.Linq;
using MonoShare.Maui;
using C = ClientPackets;
using S = ServerPackets;

namespace MonoShare.MirNetwork;

internal sealed class SinglePlayerPacketSimulator
{
    private readonly LocalAccountStore _accounts = new();

    public void Reset() { }

    public void Handle(Packet packet)
    {
        if (packet == null) return;

        switch (packet)
        {
            case C.ClientVersion:
                Network.InjectLocalPacket(new S.ClientVersion { Result = 1 });
                break;

            case C.NewAccount account:
                _accounts.Register(account.AccountID, account.Password, out byte registerResult);
                Network.InjectLocalPacket(new S.NewAccount { Result = registerResult });
                break;

            case C.Login login:
                if (_accounts.Login(login.AccountID, login.Password, out var characters, out byte loginResult))
                    Network.InjectLocalPacket(new S.LoginSuccess { Characters = characters });
                else
                    Network.InjectLocalPacket(new S.Login { Result = loginResult });
                break;

            case C.NewCharacter character:
                SelectInfo? created = _accounts.CreateCharacter(
                    character.Name, character.Gender, character.Class, out byte createResult);
                if (created == null)
                    Network.InjectLocalPacket(new S.NewCharacter { Result = createResult });
                else
                    Network.InjectLocalPacket(new S.NewCharacterSuccess { CharInfo = created });
                break;

            case C.StartGame start:
                SelectInfo? selected = _accounts.FindCharacter(start.CharacterIndex);
                if (selected == null)
                {
                    Network.InjectLocalPacket(new S.StartGame { Result = 2, Resolution = 800 });
                    break;
                }

                S.MapInformation map = BuildMapInformation();
                if (string.IsNullOrWhiteSpace(map.FileName))
                {
                    Network.InjectLocalPacket(new S.StartGame { Result = 3, Resolution = 800 });
                    break;
                }

                Network.InjectLocalPacket(new S.StartGame { Result = 4, Resolution = 800 });
                Network.InjectLocalPacket(BuildUserInformation(selected));
                Network.InjectLocalPacket(map);
                Network.InjectLocalPacket(new S.UserLocation
                {
                    Location = new Point(100, 100),
                    Direction = MirDirection.Down,
                });
                break;

            case C.KeepAlive:
            case C.Disconnect:
                break;

            default:
                // Other game actions remain deliberately unimplemented in this flow-only simulator.
                break;
        }
    }

    private static S.UserInformation BuildUserInformation(SelectInfo selected) => new()
    {
        ObjectID = 1,
        RealId = 1,
        Name = selected.Name,
        Class = selected.Class,
        Gender = selected.Gender,
        Level = selected.Level,
        // UserLocation is injected after MapInformation; start from an unset position
        // so GameScene.UserLocation actually inserts the character into the map.
        Location = Point.Empty,
        Direction = MirDirection.Down,
        Hair = 0,
        HP = 100,
        MP = 100,
        Experience = 0,
        MaxExperience = 100,
        Inventory = Array.Empty<UserItem>(),
        Equipment = Array.Empty<UserItem>(),
        QuestInventory = Array.Empty<UserItem>(),
    };

    private static S.MapInformation BuildMapInformation()
    {
        string fileName = Settings.SinglePlayerMapFileName;
        if (string.IsNullOrWhiteSpace(fileName))
            fileName = AndroidResourcePath.FindFirstMapFileName();

        return new S.MapInformation
        {
            MapIndex = 0,
            FileName = fileName,
            Title = string.IsNullOrWhiteSpace(Settings.SinglePlayerMapTitle)
                ? System.IO.Path.GetFileNameWithoutExtension(fileName)
                : Settings.SinglePlayerMapTitle,
            MiniMap = 0,
            BigMap = 0,
            Lights = LightSetting.Normal,
            Lightning = false,
            Fire = false,
            MapDarkLight = 0,
            Music = 0,
            WeatherParticles = WeatherSetting.无效果,
        };
    }
}
'''

write_new("Client_MonoGame.Shared/Maui/AndroidResourcePath.cs", android_path)
write_new("Client_MonoGame.Shared/MirNetwork/LocalAccountStore.cs", account_store)
write_new("Client_MonoGame.Shared/MirNetwork/SinglePlayerPacketSimulator.cs", simulator)

edit("Client_MonoGame.Shared/Settings.cs", [
    ("    class Settings\n    {\n", """    class Settings
    {
#if REAL_ANDROID
        public static bool SinglePlayerMode = true;
#else
        public static bool SinglePlayerMode = false;
#endif
        public static string SinglePlayerMapFileName = string.Empty;
        public static string SinglePlayerMapTitle = string.Empty;
        public static string Mir2Root = "/storage/emulated/0/mir2";
""", "single-player settings"),
    ("        public static void ConfigureClientRoot(string absolutePath)\n        {\n            if (!string.IsNullOrWhiteSpace(absolutePath))\n                P_Client = absolutePath;\n\n            ClientResourceLayout.Configure(P_Client);\n            Reader = CreateReader();\n        }\n", """        public static void ConfigureClientRoot(string absolutePath)
        {
#if REAL_ANDROID
            if (SinglePlayerMode)
            {
                MonoShare.Maui.AndroidResourcePath.Configure(Mir2Root);
                P_Client = MonoShare.Maui.AndroidResourcePath.Root;
            }
            else
#endif
            if (!string.IsNullOrWhiteSpace(absolutePath))
                P_Client = absolutePath;

            ClientResourceLayout.Configure(P_Client);
            Reader = CreateReader();
        }
""", "Android client-root routing"),
    ("            GameLanguage.LoadClientLanguage(LanguageFilePath);\n", """            GameLanguage.LoadClientLanguage(LanguageFilePath);

            SinglePlayerMode = Reader.ReadBoolean("SinglePlayer", "Enabled", SinglePlayerMode);
            SinglePlayerMapFileName = Reader.ReadString("SinglePlayer", "MapFileName", SinglePlayerMapFileName)?.Trim() ?? string.Empty;
            SinglePlayerMapTitle = Reader.ReadString("SinglePlayer", "MapTitle", SinglePlayerMapTitle)?.Trim() ?? string.Empty;
            Mir2Root = Reader.ReadString("SinglePlayer", "Mir2Root", Mir2Root)?.Trim() ?? string.Empty;
#if REAL_ANDROID
            // This APK is the offline single-player variant; config cannot silently re-enable TCP.
            SinglePlayerMode = true;
#endif
""", "single-player configuration load"),
    ("        public static void Save()\n        {\n", """        public static void Save()
        {
            Reader.Write("SinglePlayer", "Enabled", SinglePlayerMode);
            Reader.Write("SinglePlayer", "MapFileName", SinglePlayerMapFileName ?? string.Empty);
            Reader.Write("SinglePlayer", "MapTitle", SinglePlayerMapTitle ?? string.Empty);
            Reader.Write("SinglePlayer", "Mir2Root", Mir2Root ?? string.Empty);
""", "single-player configuration save"),
])

edit("Client_MonoGame.Shared/MirNetwork/Network.cs", [
    ("    static class Network\n    {\n", """    static class Network
    {
        private static readonly SinglePlayerPacketSimulator _singlePlayerSimulator =
            new SinglePlayerPacketSimulator();
""", "simulator field"),
    ("        public static void Connect()\n        {\n", """        public static void Connect()
        {
            if (Settings.SinglePlayerMode)
            {
                _receiveList = new ConcurrentQueue<Packet>();
                _sendList = new ConcurrentQueue<Packet>();
                _rawData = Array.Empty<byte>();
                Connected = true;
                TimeConnected = GetRuntimeTimeMs();
                TimeOutTime = long.MaxValue;
                _singlePlayerSimulator.Reset();
                EnqueuePacketTraceLine($"[{CMain.Now:yyyy-MM-dd HH:mm:ss.fff}] LOCAL CONNECT");
                InjectLocalPacket(new S.Connected());
                return;
            }

""", "local Connect branch"),
    ("        private static void BackgroundKeepAliveTick(object state)\n        {\n", """        private static void BackgroundKeepAliveTick(object state)
        {
            if (Settings.SinglePlayerMode)
                return;

""", "local keepalive guard"),
    ("        public static void Disconnect()\n        {\n            if (_client == null) return;\n", """        public static void Disconnect()
        {
            if (Settings.SinglePlayerMode)
            {
                Connected = false;
                TimeConnected = 0;
                _sendList = null;
                _receiveList = null;
                EnqueuePacketTraceLine($"[{CMain.Now:yyyy-MM-dd HH:mm:ss.fff}] LOCAL DISCONNECT");
                FlushPacketTraceIfDue(force: true);
                return;
            }

            if (_client == null) return;
""", "local Disconnect branch"),
    ("            if (_paused)\n                return;\n\n            if (_client == null || !_client.Connected)\n", """            if (_paused)
                return;

            if (Settings.SinglePlayerMode)
            {
                while (_receiveList != null && _receiveList.TryDequeue(out Packet localPacket))
                {
                    if (localPacket == null) continue;
                    IEnumerable<byte> packetBytesEnumerable = localPacket.GetPacketBytes();
                    byte[] packetBytes = packetBytesEnumerable as byte[] ?? packetBytesEnumerable.ToArray();
                    TracePacket("LOCAL-RECV", localPacket, packetBytes.Length);
                    MirScene.ActiveScene?.ProcessPacket(localPacket);
                }
                FlushPacketTraceIfDue();
                return;
            }

            if (_client == null || !_client.Connected)
""", "local Process branch"),
    ("        private static bool ShouldReconnectHandshake()\n        {\n", """        private static bool ShouldReconnectHandshake()
        {
            if (Settings.SinglePlayerMode)
                return false;

""", "local reconnect guard"),
    ("        public static void Enqueue(Packet p)\n        {\n            if (p == null)\n                return;\n\n", """        public static void Enqueue(Packet p)
        {
            if (p == null)
                return;

            if (Settings.SinglePlayerMode)
            {
                try
                {
                    IEnumerable<byte> packetBytesEnumerable = p.GetPacketBytes();
                    byte[] packetBytes = packetBytesEnumerable as byte[] ?? packetBytesEnumerable.ToArray();
                    TracePacket("LOCAL-SEND", p, packetBytes.Length);
                    _singlePlayerSimulator.Handle(p);
                }
                catch (Exception ex)
                {
                    CMain.SaveError($"Local packet simulation failed: {ex}");
                }
                return;
            }

""", "local Enqueue branch"),
    ("        private static void FlushPreSendPacketsIfConnected()\n", """        internal static void InjectLocalPacket(Packet packet)
        {
            if (packet == null)
                return;

            _receiveList ??= new ConcurrentQueue<Packet>();
            _receiveList.Enqueue(packet);
            EnqueuePacketTraceLine($"[{CMain.Now:yyyy-MM-dd HH:mm:ss.fff}] LOCAL-INJECT Packet={packet.Index}");
        }

        private static void FlushPreSendPacketsIfConnected()
""", "local packet injection"),
])

edit("Client_MonoGame.Shared/Maui/Services/MobileBootstrapCoordinator.cs", [
    ("            Settings.Load();\n            ClientResourceLayout.EnsureWritableResourceDirectories();\n", """            Settings.Load();
#if REAL_ANDROID
            if (Settings.SinglePlayerMode)
            {
                string resolvedRoot = AndroidResourcePath.ResolveRoot(Settings.Mir2Root);
                if (!string.Equals(resolvedRoot, ClientResourceLayout.ClientRoot, StringComparison.OrdinalIgnoreCase))
                {
                    Settings.ConfigureClientRoot(Settings.Mir2Root);
                    Settings.Load();
                }
            }
#endif
            if (Settings.SinglePlayerMode)
            {
                Settings.BootstrapAutoDownloadPackages = false;
                Settings.MicroBaseUrl = string.Empty;
                Settings.AsynDownLoadIPAddress = string.Empty;
                try { CMain.SaveLog($"Single-player resource root: {ClientResourceLayout.ClientRoot}"); } catch { }
            }
            ClientResourceLayout.EnsureWritableResourceDirectories();
""", "disable remote bootstrap"),
    ("        await EnsureInitializedAsync().ConfigureAwait(false);\n        ClientResourceLayout.ProcessPendingPackageRequestsNow();\n", """        await EnsureInitializedAsync().ConfigureAwait(false);
        if (Settings.SinglePlayerMode)
            return;

        ClientResourceLayout.ProcessPendingPackageRequestsNow();
""", "disable bootstrap tick"),
    ("        while (await timer.WaitForNextTickAsync(cancellationToken).ConfigureAwait(false))\n        {\n            try\n", """        while (await timer.WaitForNextTickAsync(cancellationToken).ConfigureAwait(false))
        {
            if (Settings.SinglePlayerMode)
                continue;

            try
""", "disable background downloader"),
])

edit("Client_MonoGame.Shared/MirScenes/PreLoginUpdateScene.cs", [
    ("        public override void Process()\n        {\n", """        public override void Process()
        {
            if (Settings.SinglePlayerMode)
            {
                GoToLoginScene();
                return;
            }

""", "bypass pre-login remote update"),
])

edit("Client_MonoGame.Shared/ClientResourceLayout.cs", [
    ("        public static void Configure(string clientRoot)\n        {\n            _clientRoot = NormalizeRoot(clientRoot);\n        }\n", """        public static void Configure(string clientRoot)
        {
            _clientRoot = NormalizeRoot(clientRoot);
            try
            {
                CMain.SaveLog($"ResourceRoot configured: {_clientRoot}");
            }
            catch
            {
            }
        }
""", "resource root trace"),
])


edit("Client_MonoGame.Shared/MirGraphics/MicroLibraryHelper.cs", [
    ("        public static bool IsConfigured =>\n            TryGetBaseUri(out _)", """        public static bool IsConfigured =>
            !Settings.SinglePlayerMode
            && TryGetBaseUri(out _)""", "disable micro library network"),
])

edit("Client_MonoGame.Shared/MirSounds/MicroSoundHelper.cs", [
    ("        public static bool IsConfigured =>\n            TryGetBaseUri(out _)", """        public static bool IsConfigured =>
            !Settings.SinglePlayerMode
            && TryGetBaseUri(out _)""", "disable micro sound network"),
])

edit("Client_MonoGame.Shared/MirGraphics/AsynDownLoadResources.cs", [
    ("        public void Add(string resourcePath, Action callback)\n        {\n", """        public void Add(string resourcePath, Action callback)
        {
            if (Settings.SinglePlayerMode)
                return;

""", "disable asynchronous remote resource fallback"),
    ("        public void TryNotifyExisting()\n        {\n", """        public void TryNotifyExisting()
        {
            if (Settings.SinglePlayerMode)
                return;

""", "disable asynchronous remote retry"),
])


edit("Client_MonoGame.Shared/ClientResourceLayout.cs", [
    ("        private static string _clientRoot = NormalizeRoot(AppContext.BaseDirectory);\n", """        private static string _clientRoot = NormalizeRoot(AppContext.BaseDirectory);
        private static readonly object LocalResourceTraceGate = new object();
        private static readonly HashSet<string> ReportedLocalResourceTraces = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
""", "resource trace state"),
    ("        public static string ResolveLibraryFilePath(string relativeOrAbsoluteFilePath)\n        {\n            string primary = ResolvePath(relativeOrAbsoluteFilePath);\n            if (File.Exists(primary))\n                return primary;\n\n            string fallback = BuildCacheMirrorPath(primary, DataRoot, LibraryCacheRoot);\n            if (File.Exists(fallback))\n                return fallback;\n\n            if (TryHydrateFileFromPackage(primary, out string hydratedPath) && File.Exists(hydratedPath))\n                return hydratedPath;\n\n            return fallback;\n        }\n", """        public static string ResolveLibraryFilePath(string relativeOrAbsoluteFilePath)
        {
            string primary = ResolvePath(relativeOrAbsoluteFilePath);
            string fallback = BuildCacheMirrorPath(primary, DataRoot, LibraryCacheRoot);
            string resolved = primary;

            if (!File.Exists(primary))
            {
                if (File.Exists(fallback))
                    resolved = fallback;
                else if (TryHydrateFileFromPackage(primary, out string hydratedPath) && File.Exists(hydratedPath))
                    resolved = hydratedPath;
                else
                    resolved = fallback;
            }

            TraceLocalResource(relativeOrAbsoluteFilePath, resolved);
            return resolved;
        }
""", "trace library resolution"),
    ("        public static string ResolveMapFilePath(string relativeOrAbsoluteFilePath)\n        {\n            return ResolveFileWithCache(relativeOrAbsoluteFilePath, MapRoot, MapCacheRoot);\n        }\n\n        public static string ResolveSoundFilePath(string relativeOrAbsoluteFilePath)\n        {\n            return ResolveFileWithCache(relativeOrAbsoluteFilePath, SoundRoot, SoundCacheRoot);\n        }\n", """        public static string ResolveMapFilePath(string relativeOrAbsoluteFilePath)
        {
            string resolved = ResolveFileWithCache(relativeOrAbsoluteFilePath, MapRoot, MapCacheRoot);
            TraceLocalResource(relativeOrAbsoluteFilePath, resolved);
            return resolved;
        }

        public static string ResolveSoundFilePath(string relativeOrAbsoluteFilePath)
        {
            string resolved = ResolveFileWithCache(relativeOrAbsoluteFilePath, SoundRoot, SoundCacheRoot);
            TraceLocalResource(relativeOrAbsoluteFilePath, resolved);
            return resolved;
        }
""", "trace map and sound resolution"),
    ("            string resolvedPath = ResolvePath(relativeOrAbsolutePath);\n", """            string resolvedPath = ResolvePath(relativeOrAbsolutePath);
            TraceLocalResource(relativeOrAbsolutePath, resolvedPath);
""", "trace opened resource"),
    ("        private static void TryApplyBundleInbox()\n", """        private static void TraceLocalResource(string logicalPath, string resolvedPath)
        {
            if (string.IsNullOrWhiteSpace(resolvedPath))
                return;

            string key = (logicalPath ?? string.Empty) + "|" + resolvedPath;
            lock (LocalResourceTraceGate)
            {
                if (!ReportedLocalResourceTraces.Add(key))
                    return;
            }

            try
            {
                CMain.SaveLog($"LocalResourceTrace requested={logicalPath} resolved={resolvedPath} exists={File.Exists(resolvedPath)}");
            }
            catch
            {
            }
        }

        private static void TryApplyBundleInbox()
""", "deduplicated local resource trace"),
])


edit("Client_MonoGame.Shared/Client_MonoGame.Shared.csproj", [
    ("""  <ItemGroup Condition="'$(TargetFramework)' == 'net11.0-android'">
    <PackageReference Include="Microsoft.Maui.Controls" Version="$(MauiVersion)" />
    <PackageReference Include="Microsoft.Extensions.Logging.Debug" Version="11.0.0-preview.2.*" />
""", """  <ItemGroup Condition="'$(TargetFramework)' == 'net11.0-android'">
    <PackageReference Include="Microsoft.Maui.Controls" Version="$(MauiVersion)" />
    <PackageReference Include="Microsoft.Extensions.Logging.Debug" Version="11.0.0-preview.3.*" />
    <PackageReference Include="Microsoft.Extensions.DependencyInjection.Abstractions" Version="11.0.0-preview.3.*" />
""", "add Android DI abstractions reference"),
    ("""  <ItemGroup Condition="'$(TargetFramework)' == 'net11.0-ios'">
    <PackageReference Include="Microsoft.Maui.Controls" Version="$(MauiVersion)" />
    <PackageReference Include="Microsoft.Extensions.Logging.Debug" Version="11.0.0-preview.2.*" />
""", """  <ItemGroup Condition="'$(TargetFramework)' == 'net11.0-ios'">
    <PackageReference Include="Microsoft.Maui.Controls" Version="$(MauiVersion)" />
    <PackageReference Include="Microsoft.Extensions.Logging.Debug" Version="11.0.0-preview.3.*" />
    <PackageReference Include="Microsoft.Extensions.DependencyInjection.Abstractions" Version="11.0.0-preview.3.*" />
""", "add iOS DI abstractions reference"),
])


edit("Client_MonoGame.Android/Client_MonoGame.Android.csproj", [
    ('<PackageReference Include="Microsoft.Extensions.Logging.Debug" Version="11.0.0-preview.2.*" />',
     '<PackageReference Include="Microsoft.Extensions.Logging.Debug" Version="11.0.0-preview.3.*" />',
     "align Android logging package with MAUI Preview 3"),
    ('<IsAotCompatible>true</IsAotCompatible>',
     '<IsAotCompatible>false</IsAotCompatible>',
     "disable AOT compatibility mode for initial non-AOT APK"),
])

edit("Client_MonoGame.Shared/Maui/MauiProgramExtensions.cs", [
    ("using Microsoft.Extensions.DependencyInjection;\n", "", "remove compile-time DI namespace dependency"),
    ("        builder.Services.AddSingleton<MonoShare.Maui.Services.MobileBootstrapCoordinator>();\n", "", "avoid IServiceCollection API in shared assembly"),
])

edit("Client_MonoGame.Shared/Maui/MirMobileApp.cs", [
    ("    public MirMobileApp(MobileBootstrapCoordinator coordinator)\n    {\n        MainPage = new GameHostPage();\n        _ = coordinator.EnsureInitializedAsync();\n    }\n", """    public MirMobileApp()
    {
        MainPage = new GameHostPage();
        _ = new MobileBootstrapCoordinator().EnsureInitializedAsync();
    }
""", "construct bootstrap coordinator without MAUI DI registration"),
])

edit("Client_MonoGame.Android/MainApplication.cs", [
    ("using Android.Runtime;\n", "using Android.Runtime;\nusing Microsoft.Maui;\n", "import MAUI Android application base type"),
])

print("Single-player overlay applied successfully.")

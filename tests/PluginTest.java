import com.mkapp.solardroid.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Plugins nativos: build.settings, .tgz, ABI e verificação do projeto. */
public class PluginTest {
    static int failures, total;

    static void ok(boolean condition, String what) {
        total++;
        if (!condition) { failures++; System.out.println("FALHOU: " + what); }
    }

    static byte[] elf(int machine, boolean is64) {
        byte[] b = new byte[64];
        b[0] = 0x7F; b[1] = 'E'; b[2] = 'L'; b[3] = 'F';
        b[4] = (byte) (is64 ? 2 : 1);
        b[5] = 1;
        b[18] = (byte) (machine & 0xFF);
        b[19] = (byte) (machine >> 8);
        return b;
    }

    static final String EXAMPLE =
        "settings =\n{\n    plugins =\n    {\n        [\"plugin.s3d\"] =\n        {\n"
        + "            publisherId = \"com.kan98\",\n            supportedPlatforms =\n            {\n"
        + "                android =\n                {\n"
        + "                    url = \"https://github.com/kan6868/solar3d/releases/download/v0.12.1/plugin.s3d-android.tgz\"\n"
        + "                }\n            }\n        }\n    }\n}\n";

    public static void main(String[] args) throws Exception {
        // ---- build.settings do exemplo
        List<PluginTools.Spec> specs = PluginTools.parseSettings(EXAMPLE);
        ok(specs.size() == 1, "um plugin no exemplo");
        PluginTools.Spec s = specs.get(0);
        ok(s.name.equals("plugin.s3d"), "nome do plugin");
        ok(s.publisherId.equals("com.kan98"), "publisherId");
        ok("https://github.com/kan6868/solar3d/releases/download/v0.12.1/plugin.s3d-android.tgz".equals(s.url), "url android");
        ok(s.problem() == null, "exemplo é válido");

        // ---- variações de escrita
        String messy = "-- comentário com settings = { plugins }\n--[[ bloco\nsettings = {} ]]\n"
            + "settings = { orientation = { default = \"portrait\", supported = {\"portrait\"} }, android = { usesPermissions = {\"android.permission.VIBRATE\"} },\n"
            + "  plugins = {\n"
            + "    ['plugin.a'] = { publisherId = 'x.y', supportedPlatforms = { android = { url = 'https://e.com/a.tgz' }, iphone = { url = 'https://e.com/a-ios.tgz' } } };\n"
            + "    [\"plugin.b\"] = { publisherId = \"x.y\", supportedPlatforms = { ['mac-sim'] = { url = \"u\" } } },\n"
            + "    [\"plugin.c\"] = { supportedPlatforms = { android = { url = \"http://e.com/c.tgz\" } } },\n"
            + "    [\"plugin.d\"] = { supportedPlatforms = { android = { url = [[https://e.com/d.tgz]] } } },\n"
            + "  },\n}\n";
        List<PluginTools.Spec> m = PluginTools.parseSettings(messy);
        ok(m.size() == 4, "quatro plugins: " + m.size());
        ok(m.get(0).url.equals("https://e.com/a.tgz"), "aspas simples e ; entre itens");
        ok(m.get(1).url == null && m.get(1).problem() != null, "sem android.url");
        ok(m.get(2).problem() != null && m.get(2).problem().contains("https"), "http recusado");
        ok(m.get(3).url.equals("https://e.com/d.tgz"), "colchete longo");
        ok(PluginTools.downloadable(m).size() == 3, "downloadable ignora quem não tem url");
        ok(PluginTools.parseSettings("settings = { orientation = {} }").isEmpty(), "sem plugins");
        ok(PluginTools.parseSettings("isso nem é lua {{{").isEmpty(), "lixo não quebra");
        ok(PluginTools.parseSettings("").isEmpty(), "vazio");
        ok(new PluginTools.Spec("../x", "", "https://a").problem() != null, "nome com ../ recusado");
        ok(PluginTools.parseSettings("settings = { plugins = { [\"plugin.zip\"] = { supportedPlatforms = { android = { url = \"https://e/z.tgz\" } } } } }").size() == 1, "linha única");
        ok(PluginTools.downloadable(PluginTools.parseSettings("settings = { plugins = { [\"plugin.zip\"] = { supportedPlatforms = { android = { url = \"https://e/z.tgz\" } } } } }")).isEmpty(), "plugin embutido não baixa");

        // ---- modelo de build.settings: descomentar o bloco funciona
        String starter = PluginTools.starterSettings(false);
        ok(PluginTools.parseSettings(starter).isEmpty(), "modelo começa sem plugins");
        ok(LuaCheck(starter), "modelo é Lua válido");
        int from = starter.indexOf("    -- plugins =");
        String active = starter.substring(0, from) + starter.substring(from).replace("    -- ", "    ");
        List<PluginTools.Spec> a = PluginTools.parseSettings(active);
        ok(a.size() == 1 && a.get(0).name.equals("plugin.s3d") && a.get(0).problem() == null, "modelo descomentado lê o plugin");
        ok(LuaCheck(active), "modelo descomentado é Lua válido");

        // ---- .tgz: ABIs pelo ELF e pela pasta, jar avisado, lixo ignorado
        File tmp = Files.createTempDirectory("plug").toFile();
        byte[] arm64 = elf(0xB7, true), arm32 = elf(0x28, false), x86 = elf(0x03, false), nonsense = "not elf".getBytes();
        byte[] tgz = PluginTools.makeTgz(
            new String[]{"metadata.lua", "arm64-v8a/libplugin.s3d.so", "armeabi-v7a/libplugin.s3d.so", "x86/libplugin.s3d.so",
                "libextra.so", "../../evil/libevil.so", "corona.jar", "armeabi-v7a/libnaoelf.so"},
            new byte[][]{"return {}".getBytes(), arm64, arm32, x86, arm64, arm32, new byte[700], nonsense});
        PluginTools.Installed inst = PluginTools.extractTgz(s, new ByteArrayInputStream(tgz), new File(tmp, "p"), 10_000_000);
        ok(inst.byAbi.keySet().equals(new TreeSet<String>(Arrays.asList("arm64-v8a", "armeabi-v7a", "x86"))), "ABIs achadas: " + inst.byAbi.keySet());
        ok(new File(tmp, "p/arm64-v8a/libplugin.s3d.so").isFile(), "arm64 gravada");
        ok(new File(tmp, "p/arm64-v8a/libextra.so").isFile(), "ELF sem pasta usa o cabeçalho");
        ok(new File(tmp, "p/armeabi-v7a/libevil.so").isFile() && !new File(tmp, "evil").exists() && !new File(tmp.getParentFile(), "evil").exists(), "../ no nome não escapa");
        ok(new File(tmp, "p/armeabi-v7a/libnaoelf.so").isFile(), "sem ELF usa a pasta");
        ok(!new File(tmp, "p/metadata.lua").exists() && !new File(tmp, "p/corona.jar").exists(), "só .so é gravado");
        ok(inst.warnings.toString().contains(".jar"), "aviso de jar");
        ok(PluginTools.scan(s, new File(tmp, "p")).byAbi.get("arm64-v8a").size() == 2, "scan relê o cache");

        ok("arm64-v8a".equals(PluginTools.abiOfElf(elf(0xB7, true))) && "x86_64".equals(PluginTools.abiOfElf(elf(0x3E, true)))
            && PluginTools.abiOfElf(nonsense) == null, "abiOfElf");

        boolean cut = false;
        try { PluginTools.extractTgz(s, new ByteArrayInputStream(Arrays.copyOf(tgz, tgz.length / 2)), new File(tmp, "q"), 10_000_000); }
        catch (IOException e) { cut = true; }
        ok(cut, "tgz cortado dá erro");
        boolean big = false;
        try { PluginTools.extractTgz(s, new ByteArrayInputStream(tgz), new File(tmp, "r"), 100); }
        catch (IOException e) { big = e.getMessage().contains("grande"); }
        ok(big, "limite de tamanho");
        boolean notGz = false;
        try { PluginTools.extractTgz(s, new ByteArrayInputStream("<html>404</html>".getBytes()), new File(tmp, "t"), 1000); }
        catch (IOException e) { notGz = true; }
        ok(notGz, "página de erro não é tgz");

        // ---- ABIs comuns para o APK
        PluginTools.Installed only64 = new PluginTools.Installed(s);
        only64.byAbi.put("arm64-v8a", new ArrayList<File>());
        PluginTools.Installed both = new PluginTools.Installed(s);
        both.byAbi.put("arm64-v8a", new ArrayList<File>());
        both.byAbi.put("armeabi-v7a", new ArrayList<File>());
        List<String> template = Arrays.asList("arm64-v8a", "armeabi-v7a");
        ok(PluginTools.commonAbis(template, Arrays.asList(both, only64)).equals(Arrays.asList("arm64-v8a")), "interseção das ABIs");
        ok(PluginTools.commonAbis(template, Arrays.asList(both)).size() == 2, "todas as ABIs");
        ok(PluginTools.commonAbis(template, new ArrayList<PluginTools.Installed>()).size() == 2, "sem plugins mantém tudo");
        PluginTools.Installed x86only = new PluginTools.Installed(s);
        x86only.byAbi.put("x86", new ArrayList<File>());
        ok(PluginTools.commonAbis(template, Arrays.asList(x86only)).isEmpty(), "plugin só x86: nada em comum");

        // ---- verificador de projeto
        File proj = new File(tmp, "jogo");
        proj.mkdirs();
        FileUtil.write(new File(proj, "config.lua"), Templates.configLua(false));
        FileUtil.write(new File(proj, "main.lua"),
            "local s3d = require(\"plugin.s3d\")\nlocal z = require(\"plugin.zip\")\nlocal o = require(\"plugin.openssl\")\n");
        List<ProjectCheck.Finding> f1 = ProjectCheck.run(proj);
        String all1 = f1.toString();
        ok(all1.contains("plugin.s3d") && all1.contains("plugin.openssl"), "plugins não declarados viram aviso");
        ok(!all1.contains("plugin.zip"), "plugin embutido não avisa");
        for (ProjectCheck.Finding f : f1) ok(!f.error, "plugin não declarado é aviso, não erro");
        FileUtil.write(new File(proj, "build.settings"), EXAMPLE);
        String all2 = ProjectCheck.run(proj).toString();
        ok(!all2.contains("plugin.s3d") && all2.contains("plugin.openssl"), "declarado some do aviso");

        System.out.println(failures == 0 ? "PluginTest: " + total + " verificações ok" : "PluginTest: " + failures + " falha(s)");
        if (failures > 0) System.exit(1);
    }

    static boolean LuaCheck(String code) { return LuaTools.check(code) == null; }
}

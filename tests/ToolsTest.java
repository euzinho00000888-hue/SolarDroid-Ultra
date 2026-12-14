import com.mkapp.solardroid.*;
import java.io.*;
import java.nio.file.*;
import java.util.zip.*;

public class ToolsTest {
    static int failures, total;

    static void ok(boolean condition, String what) {
        total++;
        if (!condition) { failures++; System.out.println("FALHOU: " + what); }
    }

    static boolean valid(String code) { return LuaTools.check(code) == null; }

    public static void main(String[] args) throws Exception {
        ok(valid("if a then b() elseif c then d() else e() end"), "if/elseif/else");
        ok(valid("for i=1,3 do while x do repeat y() until z end end"), "laços");
        ok(valid("local f = function() return { a = {1,2}, b = t[1] } end"), "funções e tabelas");
        ok(valid("print('end') -- end\n--[[ if ( ]] local s = [==[ do { ]==]"), "textos e comentários ignorados");
        ok(valid("x = 'it\\'s' y = \"a\\\"b\""), "aspas escapadas");
        ok(!valid("function a()\n  print(1)\n"), "end faltando");
        ok(LuaTools.check("x = 1\nprint('a)\n").line == 2, "linha do texto aberto");
        ok(!valid("print(1))"), "parêntese sobrando");
        ok(!valid("repeat x() end"), "repeat fechado com end");
        ok(!valid("--[[ sem fim"), "comentário aberto");
        for (int i = 0; i < Templates.NAMES.length; i++) ok(valid(Templates.mainLua(i)), "modelo " + Templates.NAMES[i]);
        for (String[] s : Templates.SNIPPETS) ok(valid(s[1]), "trecho " + s[0]);
        ok(valid(Templates.configLua(true)), "config.lua");
        ok(LuaTools.nextIndent("function a()").equals("    "), "recuo function");
        ok(LuaTools.nextIndent("    x = 1").equals("    "), "recuo mantido");
        ok(LuaTools.nextIndent("if a then b() end").equals(""), "bloco fechado na linha");
        ok(LuaTools.nextIndent("else").equals("    "), "recuo else");
        String[] e = LuaTools.lastErrorLocation("oi\n[ERRO] /data/x/main.lua:12: attempt to call nil");
        ok(e != null && e[0].equals("main.lua") && e[1].equals("12"), "linha do erro");
        ok(FileUtil.slug("Meu Jogo Ação!").equals("Meu-Jogo-Acao"), "slug");
        ok(!FileUtil.isValidName("../x") && !FileUtil.isValidName("a/b") && FileUtil.isValidName("Meu Jogo 2"), "nomes");

        File tmp = Files.createTempDirectory("sd").toFile();
        File project = new File(tmp, "p");
        new File(project, "img").mkdirs();
        FileUtil.write(new File(project, "main.lua"), "print(1)\n");
        FileUtil.write(new File(project, "config.lua"), Templates.configLua(true));
        FileUtil.write(new File(project, "img/a.txt"), "a");

        ByteArrayOutputStream pc = new ByteArrayOutputStream();
        Exporter.forPc(project, "p", "p/", pc);
        File out = new File(tmp, "out");
        FileUtil.unzip(new ByteArrayInputStream(pc.toByteArray()), out);
        ok(new File(out, "main.lua").exists() && new File(out, "img/a.txt").exists(), "zip PC ida e volta");
        ok(FileUtil.read(new File(out, "build.settings")).contains("landscapeRight"), "orientação no build.settings");
        ok(new File(out, "abrir-no-pc.bat").exists(), "atalho do Windows");
        if (args.length > 0) {
            OutputStream f = new FileOutputStream(args[0]);
            Exporter.forPc(project, "p", "", f);
            f.close();
        }

        ByteArrayOutputStream evil = new ByteArrayOutputStream();
        ZipOutputStream z = new ZipOutputStream(evil);
        z.putNextEntry(new ZipEntry("../fora.txt"));
        z.write(1);
        z.close();
        boolean refused = false;
        try {
            FileUtil.unzip(new ByteArrayInputStream(evil.toByteArray()), new File(tmp, "evil"));
        } catch (IOException ex) {
            refused = true;
        }
        ok(refused && !new File(tmp, "fora.txt").exists(), "zip malicioso recusado");
        FileUtil.delete(tmp);

        System.out.println((total - failures) + "/" + total + " testes Java passaram");
        if (failures > 0) System.exit(1);
    }
}

import com.mkapp.solardroid.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

public class AiTest {
    static int failures, total;
    static void ok(boolean c, String what) { total++; if (!c) { failures++; System.out.println("FALHOU: " + what); } }

    public static void main(String[] a) throws Exception {
        // ---- leitura da resposta ----
        String reply = "Feito!\n@@@FILE main.lua\n```lua\nprint('oi')\n```\n@@@END\nTexto\n@@@FILE sub/a.lua\nreturn 1\n@@@END\nFim";
        List<AiProtocol.Change> ch = AiProtocol.parse(reply);
        ok(ch.size() == 2, "dois arquivos");
        ok(ch.get(0).path.equals("main.lua") && ch.get(0).content.equals("print('oi')\n"), "cerca de markdown removida");
        ok(ch.get(1).path.equals("sub/a.lua") && ch.get(1).content.equals("return 1\n"), "segundo arquivo");
        ok(AiProtocol.parse("@@@FILE x.lua\nlinha sem fim").isEmpty(), "arquivo cortado é ignorado");
        ok(AiProtocol.parse("@@@FILE `x.lua`\na\n@@@END").get(0).path.equals("x.lua"), "crases no nome");
        ok(AiProtocol.parse("sem arquivos").isEmpty(), "sem arquivos");
        String shown = AiProtocol.display(reply);
        ok(shown.contains("[arquivo main.lua, 3 linhas]") == false || shown.contains("[arquivo main.lua"), "resumo do arquivo");
        ok(!shown.contains("print('oi')"), "código escondido na conversa");
        ok(AiProtocol.display("Oi\n@@@FILE a.lua\nx\ny").contains("[escrevendo a.lua, 2 linhas...]"), "arquivo em andamento");

        // ---- recusas ----
        File tmp = Files.createTempDirectory("ai").toFile();
        File p = new File(tmp, "jogo");
        new File(p, "img").mkdirs();
        FileUtil.write(new File(p, "main.lua"), "print(1)\n");
        FileUtil.write(new File(p, "config.lua"), "application = {}\n");
        String[] bad = {"../x.lua", "/etc/x.lua", ".git/config.lua", "a/../../b.lua", "x.png", "x.exe", "a b$.lua", "x.sh", ""};
        for (String b : bad) ok(AiProtocol.refuse(p, new AiProtocol.Change(b, "x")) != null, "recusa " + b);
        ok(AiProtocol.refuse(p, new AiProtocol.Change("src/nave 2.lua", "x")) == null, "aceita subpasta e espaço");
        ok(AiProtocol.refuse(p, new AiProtocol.Change("a.settings", "x")) == null, "aceita .settings");

        // ---- aplicar ----
        List<AiProtocol.Change> list = new ArrayList<AiProtocol.Change>();
        list.add(new AiProtocol.Change("main.lua", "print(2)\n"));
        list.add(new AiProtocol.Change("src/novo.lua", "return {}\n"));
        list.add(new AiProtocol.Change("../fora.lua", "x"));
        List<String> rep = AiProtocol.apply(p, list);
        ok(rep.get(0).startsWith("alterado") && rep.get(1).startsWith("criado") && rep.get(2).startsWith("recusado"), "relatório " + rep);
        ok(FileUtil.read(new File(p, "main.lua")).equals("print(2)\n"), "main.lua gravado");
        ok(new File(p, "src/novo.lua").isFile() && !new File(tmp, "fora.lua").exists(), "só dentro do projeto");
        ok(AiProtocol.sameAsDisk(p, list.get(0)) && !AiProtocol.sameAsDisk(p, new AiProtocol.Change("main.lua", "z")), "igual ao disco");

        // ---- contexto ----
        FileUtil.write(new File(p, "widget.lua"), "ruido\n");
        FileUtil.write(new File(p, "img/a.png"), "bin");
        String ctx = AiProtocol.projectContext(p, "src/novo.lua", "[ERRO] main.lua:3: boom", 45000);
        ok(ctx.contains("=== main.lua ===") && ctx.contains("print(2)"), "main.lua no contexto");
        ok(!ctx.contains("ruido") && !ctx.contains("=== widget.lua"), "widget fora");
        ok(ctx.contains("img/a.png") && !ctx.contains("=== img/a.png"), "imagem listada, não lida");
        ok(ctx.contains("main.lua:3: boom"), "console no contexto");
        ok(ctx.indexOf("=== main.lua") < ctx.indexOf("=== src/novo.lua") && ctx.indexOf("=== src/novo.lua") < ctx.indexOf("=== config.lua"), "ordem: main, aberto, config");
        String small = AiProtocol.projectContext(p, "", "", 200);
        ok(small.contains("NÃO ENVIADOS"), "limite de tamanho avisa");

        // ---- histórico ----
        List<AiProtocol.Msg> h = new ArrayList<AiProtocol.Msg>();
        for (int i = 0; i < 10; i++) { h.add(new AiProtocol.Msg("user", "u" + i + "xxxxxxxxxx")); h.add(new AiProtocol.Msg("assistant", "a" + i + "xxxxxxxxxx")); }
        List<AiProtocol.Msg> t = AiProtocol.trim(h, 60);
        ok(t.get(0).role.equals("user") && t.get(t.size() - 1).content.startsWith("a9"), "histórico cortado começa por user");
        ok(AiProtocol.trim(h, 1).size() == 1, "sempre fica a última");

        // ---- verificador de projeto ----
        File q = new File(tmp, "q");
        new File(q, "img").mkdirs(); new File(q, "sub").mkdirs();
        FileUtil.write(new File(q, "main.lua"),
            "local a = display.newImage(\"img/Hero.png\")\nlocal b = display.newImage(\"img/ok.png\")\n"
          + "local c = display.newImage(\"img/falta.png\")\nlocal d = require(\"util\")\nlocal e = require(\"composer\")\n"
          + "-- display.newImage(\"comentario.png\")\nlocal f = display.newImage(\"logo.png\")\nlocal g = require(\"sub.mod\")\n");
        FileUtil.write(new File(q, "img/hero.png"), "x");
        FileUtil.write(new File(q, "img/ok.png"), "x");
        FileUtil.write(new File(q, "logo@2x.png"), "x");
        FileUtil.write(new File(q, "sub/mod.lua"), "return 1\n");
        FileUtil.write(new File(q, "quebrado.lua"), "function a()\n");
        String all = "";
        for (ProjectCheck.Finding f : ProjectCheck.run(q)) all += f + "\n";
        ok(all.contains("Hero.png") && all.contains("maiúsculas"), "maiúsculas trocadas: " + all);
        ok(all.contains("falta.png"), "imagem faltando");
        ok(all.contains("require(\"util\")"), "módulo faltando");
        ok(!all.contains("comentario.png") && !all.contains("ok.png") && !all.contains("composer") && !all.contains("logo.png") && !all.contains("sub.mod"), "sem falsos alarmes");
        ok(all.contains("quebrado.lua"), "sintaxe");
        ok(all.contains("config.lua"), "aviso sem config");

        // ---- zip com workflow ----
        ByteArrayOutputStream z = new ByteArrayOutputStream();
        Exporter.forPc(p, "jogo", "", z, new String[][]{{".github/workflows/solardroid-pc.yml", "name: x\n"}, {".solardroid/build-windows.ps1", "# x\n"}});
        File out = new File(tmp, "out");
        FileUtil.unzip(new ByteArrayInputStream(z.toByteArray()), out);
        ok(new File(out, ".github/workflows/solardroid-pc.yml").isFile() && new File(out, ".solardroid/build-windows.ps1").isFile() && new File(out, "main.lua").isFile(), "workflow vai no zip");

        FileUtil.delete(tmp);
        System.out.println((total - failures) + "/" + total + " testes da IA passaram");
        if (failures > 0) System.exit(1);
    }
}

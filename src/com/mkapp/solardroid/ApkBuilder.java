package com.mkapp.solardroid;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import com.android.apksig.ApkSigner;

public class ApkBuilder {

    public interface ProgressListener {
        void onProgress(String message);
    }

    private Context context;
    private File toolsDir;
    private File workDir;
    private ProgressListener listener;

    public ApkBuilder(Context context) {
        this.context = context;
        this.toolsDir = new File(context.getFilesDir(), "buildtools");
        this.workDir = new File(context.getCacheDir(), "apkbuild");
    }

    public void setProgressListener(ProgressListener l) {
        this.listener = l;
    }

    private void log(String msg) {
        if (listener != null) {
            listener.onProgress(msg);
        }
    }

    public File getAapt2() {
        return new File(context.getApplicationInfo().nativeLibraryDir, "libaapt2tool.so");
    }

    public File getAndroidJar() {
        return new File(toolsDir, "android.jar");
    }

    public File getKeystore() {
        return new File(toolsDir, "solardroid.keystore");
    }

    public void ensureToolsExtracted() throws Exception {
        File stampFile = new File(toolsDir, "stamp");
        String stamp = String.valueOf(new File(context.getApplicationInfo().sourceDir).lastModified());
        if (!stampFile.exists() || !FileUtil.read(stampFile).equals(stamp)) {
            FileUtil.delete(toolsDir);
        }
        if (!toolsDir.exists()) {
            toolsDir.mkdirs();
        }
        extractAssetIfMissing("tools/solardroid.keystore", getKeystore());
        extractAssetIfMissing("tools/android.jar", getAndroidJar());
        extractAssetIfMissing("tools/res.zip", new File(toolsDir, "res.zip"));
        FileUtil.write(stampFile, stamp);

        if (!getAapt2().exists()) {
            throw new Exception("Este aparelho não tem o aapt2 incluído no app (arquitetura sem suporte).");
        }
    }

    private void extractAssetIfMissing(String assetPath, File destFile) throws Exception {
        if (destFile.exists() && destFile.length() > 0) {
            return;
        }
        InputStream in = context.getAssets().open(assetPath);
        OutputStream out = new FileOutputStream(destFile);
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        in.close();
        out.close();
    }

    public File getTemplateApk() {
        ApplicationInfo appInfo = context.getApplicationInfo();
        return new File(appInfo.sourceDir);
    }

    private File prepareWorkDir() throws Exception {
        if (workDir.exists()) {
            deleteRecursive(workDir);
        }
        workDir.mkdirs();
        return workDir;
    }

    private void deleteRecursive(File f) {
        if (f.isDirectory()) {
            File[] children = f.listFiles();
            if (children != null) {
                for (File child : children) {
                    deleteRecursive(child);
                }
            }
        }
        f.delete();
    }

    private String readOrientationFromConfig(File projectDir) {
        File configFile = new File(projectDir, "config.lua");
        if (!configFile.exists()) {
            return "portrait";
        }
        try {
            StringBuilder sb = new StringBuilder();
            java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(new FileInputStream(configFile), "UTF-8"));
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append("\n");
            }
            reader.close();
            String content = sb.toString();
            int idx = content.indexOf("solarDroid");
            if (idx < 0) return "portrait";
            String after = content.substring(idx);
            java.util.regex.Pattern p = java.util.regex.Pattern.compile("orientation\\s*=\\s*[\"']([a-zA-Z]+)[\"']");
            java.util.regex.Matcher m = p.matcher(after);
            if (m.find()) {
                return m.group(1).toLowerCase();
            }
        } catch (Exception e) {
            // ignora, usa padrao
        }
        return "portrait";
    }

    private static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static List<String> permissions(File projectDir) {
        List<String> result = new ArrayList<String>();
        try {
            String text = FileUtil.read(new File(projectDir, "config.lua"));
            java.util.regex.Matcher block = java.util.regex.Pattern.compile("permissions\\s*=\\s*\\{([^}]*)\\}").matcher(text);
            if (block.find()) {
                java.util.regex.Matcher m = java.util.regex.Pattern.compile("[\"']([A-Za-z0-9_.]+)[\"']").matcher(block.group(1));
                while (m.find()) if (!m.group(1).equals("android.permission.INTERNET")) result.add(m.group(1));
            }
        } catch (Exception e) {
            // sem config.lua: sem permissões extras
        }
        return result;
    }

    private String generateManifest(File projectDir, boolean hasIcon, String packageName, String appName, String versionName, int versionCode, String orientation) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n");
        sb.append("<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"\n");
        sb.append("    package=\"").append(packageName).append("\"\n");
        sb.append("    android:versionCode=\"").append(versionCode).append("\"\n");
        sb.append("    android:versionName=\"").append(xml(versionName)).append("\">\n");
        sb.append("    <uses-sdk android:minSdkVersion=\"21\" android:targetSdkVersion=\"34\" />\n");
        sb.append("    <uses-feature android:glEsVersion=\"0x00020000\" android:required=\"true\" />\n");
        sb.append("    <uses-permission android:name=\"android.permission.INTERNET\" />\n");
        for (String p : permissions(projectDir)) {
            sb.append("    <uses-permission android:name=\"").append(p).append("\" />\n");
        }
        sb.append("    <application\n");
        sb.append("        android:extractNativeLibs=\"true\"\n");
        if (hasIcon) sb.append("        android:icon=\"@mipmap/game_icon\"\n");
        sb.append("        android:label=\"").append(xml(appName)).append("\"\n");
        sb.append("        android:allowBackup=\"true\"\n");
        sb.append("        android:hardwareAccelerated=\"true\"\n");
        sb.append("        android:theme=\"@android:style/Theme.Material.NoActionBar\"\n");
        sb.append(">\n");
        String androidOrientation = orientation.equals("landscape") ? "landscape" : "portrait";
        sb.append("        <activity\n");
        sb.append("            android:name=\"com.mkapp.solardroid.StandaloneRunActivity\"\n");
        sb.append("            android:screenOrientation=\"").append(androidOrientation).append("\"\n");
        sb.append("            android:theme=\"@android:style/Theme.Material.NoActionBar\"\n");
        sb.append("            android:exported=\"true\">\n");
        sb.append("            <intent-filter>\n");
        sb.append("                <action android:name=\"android.intent.action.MAIN\" />\n");
        sb.append("                <category android:name=\"android.intent.category.LAUNCHER\" />\n");
        sb.append("            </intent-filter>\n");
        sb.append("        </activity>\n");
        sb.append("        <activity\n");
        sb.append("            android:name=\"com.mkapp.solardroid.CrashActivity\"\n");
        sb.append("            android:exported=\"false\" />\n");
        sb.append("    </application>\n");
        sb.append("</manifest>\n");
        return sb.toString();
    }

    private void runCommand(List<String> command) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(command);
        pb.redirectErrorStream(true);
        Process process = pb.start();

        java.io.BufferedReader reader = new java.io.BufferedReader(new java.io.InputStreamReader(process.getInputStream()));
        StringBuilder output = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            output.append(line).append("\n");
        }
        int exitCode = process.waitFor();

        if (exitCode != 0) {
            throw new Exception("Comando falhou (" + command.get(0) + "): " + output.toString());
        }
    }

    public File buildApk(File projectDir, String packageName, String appName, String versionName, int versionCode) throws Exception {
        return buildApk(projectDir, packageName, appName, versionName, versionCode, new ArrayList<PluginTools.Installed>());
    }

    /** plugins = plugins nativos já baixados (Plugins.prepare); as bibliotecas vão para lib/ABI/ do APK. */
    public File buildApk(File projectDir, String packageName, String appName, String versionName, int versionCode,
                         List<PluginTools.Installed> plugins) throws Exception {
        log("Preparando ferramentas...");
        ensureToolsExtracted();

        File work = prepareWorkDir();
        File manifestFile = new File(work, "AndroidManifest.xml");
        File linkedApk = new File(work, "linked.apk");
        File finalUnsigned = new File(work, "unsigned.apk");
        File finalAligned = new File(work, "aligned.apk");
        File outputApk = new File(work, FileUtil.slug(appName) + ".apk");

        File icon = new File(projectDir, "icon.png");
        File iconFlat = null;
        if (icon.isFile()) {
            log("Preparando ícone...");
            File mipmap = new File(work, "iconres/mipmap-xxxhdpi");
            mipmap.mkdirs();
            FileUtil.copyDir(icon, new File(mipmap, "game_icon.png"));
            File compiled = new File(work, "icon.zip");
            List<String> compile = new ArrayList<String>();
            compile.add(getAapt2().getAbsolutePath());
            compile.add("compile");
            compile.add("--dir");
            compile.add(new File(work, "iconres").getAbsolutePath());
            compile.add("-o");
            compile.add(compiled.getAbsolutePath());
            runCommand(compile);
            iconFlat = compiled;
        }

        log("Gerando AndroidManifest.xml...");
        String orientation = readOrientationFromConfig(projectDir);
        String manifestContent = generateManifest(projectDir, iconFlat != null, packageName, appName, versionName, versionCode, orientation);
        FileOutputStream manifestOut = new FileOutputStream(manifestFile);
        manifestOut.write(manifestContent.getBytes("UTF-8"));
        manifestOut.close();

        log("Compilando recursos com aapt2...");
        List<String> aaptCommand = new ArrayList<String>();
        aaptCommand.add(getAapt2().getAbsolutePath());
        aaptCommand.add("link");
        aaptCommand.add("-o");
        aaptCommand.add(linkedApk.getAbsolutePath());
        aaptCommand.add("-I");
        aaptCommand.add(getAndroidJar().getAbsolutePath());
        aaptCommand.add("--manifest");
        aaptCommand.add(manifestFile.getAbsolutePath());
        aaptCommand.add("--auto-add-overlay");
        aaptCommand.add(new File(toolsDir, "res.zip").getAbsolutePath());
        if (iconFlat != null) {
            aaptCommand.add("-R");
            aaptCommand.add(iconFlat.getAbsolutePath());
        }
        runCommand(aaptCommand);

        log("Copiando estrutura da engine...");
        File templateApk = getTemplateApk();
        buildFinalApk(templateApk, linkedApk, projectDir, finalUnsigned, plugins);

        log("Assinando APK...");
        signApk(finalUnsigned, outputApk);
        finalUnsigned.delete();

        log("Concluido!");
        return outputApk;
    }

    private static String abiOfEntry(String name) {
        if (!name.startsWith("lib/")) return null;
        String[] parts = name.split("/");
        return parts.length >= 3 ? parts[1] : null;
    }

    private void buildFinalApk(File templateApk, File linkedApk, File projectDir, File outputFile,
                               List<PluginTools.Installed> plugins) throws Exception {
        // Com plugins, o APK só pode ter as arquiteturas que o app E todos os plugins trazem
        List<String> keepAbis = null;
        if (!plugins.isEmpty()) {
            java.util.Set<String> templateAbis = new java.util.HashSet<String>();
            ZipFile probe = new ZipFile(templateApk);
            Enumeration<? extends ZipEntry> pe = probe.entries();
            while (pe.hasMoreElements()) {
                String abi = abiOfEntry(pe.nextElement().getName());
                if (abi != null) templateAbis.add(abi);
            }
            probe.close();
            keepAbis = PluginTools.commonAbis(templateAbis, plugins);
            if (keepAbis.isEmpty()) {
                StringBuilder why = new StringBuilder("Nenhuma arquitetura em comum entre o app (" + templateAbis + ") e os plugins:\n");
                for (PluginTools.Installed p : plugins) why.append("• ").append(p.spec.name).append(": ").append(p.byAbi.keySet()).append("\n");
                throw new Exception(why.toString().trim());
            }
            for (String abi : templateAbis) {
                if (!keepAbis.contains(abi)) log("Sem " + abi + ": algum plugin não tem biblioteca para ela");
            }
        }

        ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(outputFile));
        java.util.Set<String> addedEntries = new java.util.HashSet<String>();
        currentZipOffset = 0;

        // 1. Copiar do linkedApk (novo Manifest + resources.arsc + res/)
        ZipFile linkedZip = new ZipFile(linkedApk);
        // resources.arsc precisa ir sem compressão e alinhado em 4 bytes: vai primeiro
        ZipEntry arsc = linkedZip.getEntry("resources.arsc");
        if (arsc != null) {
            addZipEntry(zos, linkedZip.getInputStream(arsc), arsc.getName());
            addedEntries.add(arsc.getName());
        }
        Enumeration<? extends ZipEntry> linkedEntries = linkedZip.entries();
        while (linkedEntries.hasMoreElements()) {
            ZipEntry entry = linkedEntries.nextElement();
            if (addedEntries.contains(entry.getName())) continue;
            addZipEntry(zos, linkedZip.getInputStream(entry), entry.getName());
            addedEntries.add(entry.getName());
        }
        linkedZip.close();

        // 2. Copiar do template (classes.dex, lib/, META-INF removido depois na assinatura)
        ZipFile templateZip = new ZipFile(templateApk);
        Enumeration<? extends ZipEntry> templateEntries = templateZip.entries();
        while (templateEntries.hasMoreElements()) {
            ZipEntry entry = templateEntries.nextElement();
            String name = entry.getName();
            if (addedEntries.contains(name)) continue;
            if (name.startsWith("META-INF/")) continue;
            if (name.equals("AndroidManifest.xml")) continue;
            if (name.equals("resources.arsc")) continue;
            if (name.startsWith("res/")) continue;
            if (name.startsWith("assets/")) continue;
            if (name.endsWith("/libaapt2tool.so")) continue; // ferramenta da IDE, o jogo não usa
            String abi = abiOfEntry(name);
            if (keepAbis != null && abi != null && !keepAbis.contains(abi)) continue;
            addZipEntry(zos, templateZip.getInputStream(entry), name);
            addedEntries.add(name);
        }
        templateZip.close();

        // 2b. Plugins nativos (libplugin.NOME.so). As bibliotecas da engine nunca são substituídas.
        for (PluginTools.Installed p : plugins) {
            log("Adicionando plugin " + p.spec.name + "...");
            for (String abi : keepAbis) {
                for (File so : p.byAbi.get(abi)) {
                    String entryName = "lib/" + abi + "/" + so.getName();
                    if (addedEntries.contains(entryName)) continue;
                    addZipEntry(zos, new FileInputStream(so), entryName);
                    addedEntries.add(entryName);
                }
            }
        }

        // 3. Adicionar assets do projeto do usuario (main.lua, config.lua, etc.)
        addProjectAssets(zos, projectDir, "assets/SolarProject", addedEntries);

        // bibliotecas de widget que o jogo não trouxe
        ZipFile again = new ZipFile(templateApk);
        Enumeration<? extends ZipEntry> widgetEntries = again.entries();
        while (widgetEntries.hasMoreElements()) {
            ZipEntry entry = widgetEntries.nextElement();
            String name = entry.getName();
            if (name.startsWith("assets/SolarProject/widget") && !addedEntries.contains(name)) {
                addZipEntry(zos, again.getInputStream(entry), name);
                addedEntries.add(name);
            }
        }
        again.close();

        zos.close();
    }

    private void addProjectAssets(ZipOutputStream zos, File dir, String zipPrefix, java.util.Set<String> addedEntries) throws Exception {
        File[] files = dir.listFiles();
        if (files == null) return;

        for (File f : files) {
            String entryName = zipPrefix + "/" + f.getName();
            if (f.isDirectory()) {
                addProjectAssets(zos, f, entryName, addedEntries);
            } else {
                if (addedEntries.contains(entryName)) continue;
                InputStream in = new FileInputStream(f);
                addZipEntry(zos, in, entryName);
                addedEntries.add(entryName);
            }
        }
    }

    private long currentZipOffset = 0;

    private void addZipEntry(ZipOutputStream zos, InputStream in, String name) throws Exception {
        java.io.ByteArrayOutputStream baos = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int read;
        while ((read = in.read(buffer)) != -1) {
            baos.write(buffer, 0, read);
        }
        in.close();
        byte[] data = baos.toByteArray();

        ZipEntry newEntry = new ZipEntry(name);
        if (name.equals("resources.arsc")) {
            java.util.zip.CRC32 crc = new java.util.zip.CRC32();
            crc.update(data);
            newEntry.setMethod(ZipEntry.STORED);
            newEntry.setCrc(crc.getValue());
            newEntry.setSize(data.length);
            newEntry.setCompressedSize(data.length);
            long dataStart = currentZipOffset + 30 + name.length();
            int padding = (int) ((4 - (dataStart % 4)) % 4);
            if (padding > 0) newEntry.setExtra(new byte[padding]);
        }
        zos.putNextEntry(newEntry);
        zos.write(data);
        zos.closeEntry();
        currentZipOffset += 30 + name.length() + data.length;
    }

    private void signApk(File inputApk, File outputApk) throws Exception {
        KeyStore keyStore = KeyStore.getInstance("PKCS12");
        FileInputStream keystoreStream = new FileInputStream(getKeystore());
        char[] password = "solardroid123".toCharArray();
        keyStore.load(keystoreStream, password);
        keystoreStream.close();

        String alias = "solardroid";
        PrivateKey privateKey = (PrivateKey) keyStore.getKey(alias, password);
        java.security.cert.Certificate[] certChain = keyStore.getCertificateChain(alias);

        List<X509Certificate> certs = new ArrayList<X509Certificate>();
        for (java.security.cert.Certificate c : certChain) {
            certs.add((X509Certificate) c);
        }

        ApkSigner.SignerConfig signerConfig = new ApkSigner.SignerConfig.Builder(
            "solardroid", privateKey, certs
        ).build();

        List<ApkSigner.SignerConfig> signerConfigs = new ArrayList<ApkSigner.SignerConfig>();
        signerConfigs.add(signerConfig);

        ApkSigner apkSigner = new ApkSigner.Builder(signerConfigs)
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .setMinSdkVersion(21)
            .build();

        apkSigner.sign();
    }
}

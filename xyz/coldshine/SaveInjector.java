package xyz.coldshine;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.AssetManager;
import android.os.Environment;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.Objects;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

public final class SaveInjector {

    private static final String TAG = "SaveInjector";

    // 唯一入口：在 Application 或 Activity 的 onCreate 里调用 SaveInjector.InjectSaves(this);
    public static void InjectSaves(Context context) {
        try {
            SmartDataRestoreForYou(context, context.getAssets(), context.getPackageName());
        } catch (Exception e) {
            Log.e(TAG, "全局注入失败: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void SmartDataRestoreForYou(Context context, AssetManager assetManager, String packageName) {
        SharedPreferences prefs = context.getSharedPreferences(TAG, Context.MODE_PRIVATE);

        // 检查是否是首次运行
        if (!prefs.getBoolean("notfirst", false)) {
            Log.i(TAG, "SmDR: 首次启动，开始注入存档...");

            // 立即写入标记，防止闪退后无限循环注入
            prefs.edit().putBoolean("notfirst", true).apply();

            // 1. 注入内部数据 (/data/data/包名/)
            try {
                InputStream dataStream = assetManager.open("SaveInjector/data.save");
                Log.i(TAG, "data.save: 发现内部存档，开始还原...");
                String outPath = "/data/data/" + packageName + "/";
                unZipIt(dataStream, outPath);
                Log.i(TAG, "data.save: 还原成功!");
            } catch (Exception e) {
                // 找不到文件或解压失败不影响后续流程
                Log.e(TAG, "data.save: 忽略或还原失败 - " + e.getMessage());
            }

            // 2. 注入外部 OBB 缓存 (/sdcard/Android/obb/包名/)
            try {
                InputStream obbStream = assetManager.open("SaveInjector/extobb.save");
                Log.i(TAG, "extobb.save: 发现 OBB 缓存，开始还原...");
                String outPath = context.getObbDir().getAbsolutePath() + "/";
                unZipIt(obbStream, outPath);
                Log.i(TAG, "extobb.save: 还原成功!");
            } catch (Exception e) {
                Log.e(TAG, "extobb.save: 忽略或还原失败 - " + e.getMessage());
            }

            // 3. 注入外部数据 (/sdcard/Android/data/包名/)
            try {
                InputStream extDataStream = assetManager.open("SaveInjector/extdata.save");
                Log.i(TAG, "extdata.save: 发现外部数据，开始还原...");
                String outPath = Environment.getExternalStorageDirectory().getAbsolutePath() + "/Android/data/" + packageName + "/";
                unZipIt(extDataStream, outPath);
                Log.i(TAG, "extdata.save: 还原成功!");
            } catch (Exception e) {
                Log.e(TAG, "extdata.save: 忽略或还原失败 - " + e.getMessage());
            }

            // 4. 注入根目录数据 (/sdcard/)
            try {
                InputStream rootDataStream = assetManager.open("SaveInjector/rootdata.save");
                Log.i(TAG, "rootdata.save: 发现根目录数据，开始还原...");
                String outPathRoot = Environment.getExternalStorageDirectory().getAbsolutePath() + "/";
                unZipIt(rootDataStream, outPathRoot);
                Log.i(TAG, "rootdata.save: 还原成功!");
            } catch (Exception e) {
                Log.e(TAG, "rootdata.save: 忽略或还原失败 - " + e.getMessage());
            }

            Log.i(TAG, "所有存档还原流程执行完毕！");
        } else {
            Log.i(TAG, "SmDR: 非首次启动，跳过存档注入。");
        }
    }

    // 修复后且极度健壮的标准解压引擎
    private static void unZipIt(InputStream inputStream, String outputFolder) throws Exception {
        byte[] buffer = new byte[4096]; // 加大缓冲区，提高解压速度
        File folder = new File(outputFolder);
        if (!folder.exists()) {
            folder.mkdirs();
        }

        try (ZipInputStream zipInputStream = new ZipInputStream(inputStream)) {
            ZipEntry ze = zipInputStream.getNextEntry();

            while (ze != null) {
                String fileName = ze.getName();
                File newFile = new File(outputFolder + File.separator + fileName);

                if (ze.isDirectory()) {
                    newFile.mkdirs();
                } else {
                    // 【关键修复】创建文件前，必须确保其父目录存在（应对 Zip 内的多层嵌套文件夹）
                    File parentDir = new File(Objects.requireNonNull(newFile.getParent()));
                    if (!parentDir.exists()) {
                        parentDir.mkdirs();
                    }

                    try (FileOutputStream fos = new FileOutputStream(newFile, false)) {
                        int len;
                        while ((len = zipInputStream.read(buffer)) > 0) {
                            fos.write(buffer, 0, len);
                        }
                    }
                }
                ze = zipInputStream.getNextEntry();
            }
            zipInputStream.closeEntry();
        }
    }
}

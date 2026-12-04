package dev.learninglab.opengl;

import android.app.Activity;
import android.os.Bundle;
import android.util.Log;
import android.view.Surface;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;

import java.io.File;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Activity 只负责按钮与窗口尺寸。EGL、SurfaceTexture、编解码器均由同一工作线程创建和释放。 */
public final class VideoActivity extends Activity implements SurfaceHolder.Callback {
    private TextView status;
    private Spinner effects;
    private Button previewButton, exportButton;
    private Surface window;
    private int width, height;
    private AtomicBoolean stop;
    private boolean resumed;
    private int autoEffect = -1;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state == null) {
            String effect = getIntent().getStringExtra("video_effect");
            if ("copy".equals(effect)) autoEffect = 0;
            else if ("gray".equals(effect)) autoEffect = 1;
            else if ("blur".equals(effect)) autoEffect = 2;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        effects = new Spinner(this);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
            new String[] {"原色", "灰度", "5×5 均值模糊"});
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        effects.setAdapter(choices);
        root.addView(effects);

        LinearLayout controls = new LinearLayout(this);
        previewButton = button(controls, "预览", () -> startJob(false));
        exportButton = button(controls, "导出", () -> startJob(true));
        button(controls, "停止", this::cancelJob);
        root.addView(controls);

        status = new TextView(this);
        status.setText("准备窗口");
        root.addView(status);
        SurfaceView display = new SurfaceView(this);
        display.getHolder().addCallback(this);
        root.addView(display, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        syncControls();
    }

    private Button button(LinearLayout parent, String name, Runnable handler) {
        Button button = new Button(this);
        button.setText(name);
        button.setOnClickListener(view -> handler.run());
        parent.addView(button);
        return button;
    }

    private void startJob(boolean export) {
        if (stop != null || !ready()) return;
        Surface target = window;
        int targetWidth = width, targetHeight = height;
        int effect = effects.getSelectedItemPosition();
        String[] names = {"copy", "gray", "blur"};
        File output = export ? new File(getFilesDir(), "effect-" + names[effect] + ".mp4") : null;
        AtomicBoolean cancelled = new AtomicBoolean(false);
        stop = cancelled;
        status.setText(export ? "导出固定测试视频" : "预览固定测试视频");
        syncControls();
        new Thread(() -> {
            String result;
            try {
                result = VideoJob.run(getAssets(), target, targetWidth, targetHeight,
                    effect, output, cancelled::get);
            } catch (CancellationException failure) {
                result = "已停止";
            } catch (Exception failure) {
                Log.e(PipelineRenderer.TAG, "VIDEO_FAIL", failure);
                result = "实验停止 · " + failure.getMessage();
            }
            String finalResult = result;
            runOnUiThread(() -> {
                if (isDestroyed()) return;
                stop = null;
                status.setText(finalResult);
                syncControls();
            });
        }, "opengl-video-worker").start();
    }

    private void cancelJob() {
        if (stop != null) stop.set(true);
    }

    private boolean ready() {
        return resumed && window != null && window.isValid() && width > 0 && height > 0;
    }

    private void syncControls() {
        boolean active = ready() && stop == null;
        previewButton.setEnabled(active);
        exportButton.setEnabled(active);
        if (active && autoEffect >= 0) {
            int mode = autoEffect;
            autoEffect = -1;
            effects.setSelection(mode);
            startJob(getIntent().getBooleanExtra("video_export", false));
        }
    }

    @Override protected void onResume() {
        super.onResume();
        resumed = true;
        syncControls();
    }

    @Override protected void onPause() {
        resumed = false;
        cancelJob();
        syncControls();
        super.onPause();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        window = holder.getSurface();
        status.setText("选择效果后预览或导出");
        syncControls();
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {
        if (this.width != width || this.height != height) cancelJob();
        this.width = width;
        this.height = height;
        syncControls();
    }

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        cancelJob();
        window = null;
        width = height = 0;
        syncControls();
    }
}

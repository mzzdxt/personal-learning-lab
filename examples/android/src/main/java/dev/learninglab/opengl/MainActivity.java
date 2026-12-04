package dev.learninglab.opengl;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.opengl.GLSurfaceView;
import android.widget.Button;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;

public final class MainActivity extends Activity {
    private GLSurfaceView canvas;
    private PipelineRenderer renderer;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        boolean autoCheck = getIntent().getBooleanExtra("self_test", false);
        canvas = new GLSurfaceView(this);
        canvas.setEGLContextClientVersion(3);
        canvas.setEGLConfigChooser(8, 8, 8, 8, 16, 0);
        renderer = new PipelineRenderer(autoCheck);
        canvas.setRenderer(renderer);
        canvas.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        HorizontalScrollView scrolling = new HorizontalScrollView(this);
        LinearLayout row = new LinearLayout(this);
        scrolling.addView(row);
        button(row, "三角形", () -> draw(() -> renderer.show(PipelineRenderer.TRIANGLE)));
        button(row, "索引四边形", () -> draw(() -> renderer.show(PipelineRenderer.QUAD)));
        button(row, "旋转纹理立方体", () -> draw(renderer::rotate));
        button(row, "零视口", () -> draw(() -> renderer.show(PipelineRenderer.ZERO_VIEWPORT)));
        button(row, "编译错误", () -> draw(renderer::breakShader));
        button(row, "像素自检", () -> draw(renderer::checkNextFrame));
        button(row, "视频特效", () -> startActivity(new Intent(this, VideoActivity.class)));
        root.addView(scrolling);
        root.addView(canvas, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        String effect = getIntent().getStringExtra("video_effect");
        if (saved == null && effect != null) {
            startActivity(new Intent(this, VideoActivity.class)
                .putExtra("video_effect", effect)
                .putExtra("video_export", getIntent().getBooleanExtra("video_export", false)));
        }
    }

    private void draw(Runnable task) {
        canvas.queueEvent(task);
        canvas.requestRender();
    }

    private void button(LinearLayout row, String title, Runnable tap) {
        Button button = new Button(this);
        button.setText(title);
        button.setOnClickListener(view -> tap.run());
        row.addView(button);
    }

    @Override protected void onResume() {
        super.onResume();
        canvas.onResume();
    }

    @Override protected void onPause() {
        canvas.onPause();
        super.onPause();
    }
}

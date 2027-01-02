package hev.sockstun;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.VideoView;

public class IntroActivity extends Activity {
    private boolean skipped = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        setContentView(R.layout.activity_intro);

        VideoView vv = findViewById(R.id.introVideo);
        Uri uri = Uri.parse("android.resource://" + getPackageName() + "/" + R.raw.intro);
        vv.setVideoURI(uri);
        vv.setOnPreparedListener(mp -> {
            mp.setLooping(false);
            vv.start();
        });
        vv.setOnCompletionListener(mp -> gotoMain());
        vv.setOnErrorListener((mp, what, extra) -> { gotoMain(); return true; });

        findViewById(R.id.btnSkip).setOnClickListener(v -> gotoMain());
    }

    private void gotoMain() {
        if (skipped) return;
        skipped = true;
        MainActivity.introPassed = true;
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }
}

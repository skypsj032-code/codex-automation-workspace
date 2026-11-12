package com.church.recordmod;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** System audio picker for files saved outside Logosbox's recording library. */
public final class NotebookShareActivity extends Activity {
    private static final int PICK_AUDIO = 6412;

    @Override public void onBackPressed(){
        LogosNavigation.backOrHome(this);
    }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        AppSettings.base(this);
        if (state == null) {
            Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            picker.addCategory(Intent.CATEGORY_OPENABLE);
            picker.setType("audio/*");
            picker.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            try {
                startActivityForResult(picker, PICK_AUDIO);
            } catch (Exception e) {
                Toast.makeText(this, "음악 파일 선택기를 열 수 없습니다",
                    Toast.LENGTH_LONG).show();
                LogosNavigation.backOrHome(this);
            }
        }
    }

    @Override protected void onActivityResult(int requestCode, int resultCode,
                                               Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != PICK_AUDIO) return;
        if (resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            String mime = null;
            try { mime = getContentResolver().getType(uri); }
            catch (Exception ignored) {}
            // NotebookLM is an explicitly requested external integration.
            // Do not steal focus by opening Logosbox again after a successful share.
            if(NotebookShare.shareAudio(this,uri,mime,"선택한 음성 파일")){
                finish();
                return;
            }
        }
        LogosNavigation.backOrHome(this);
    }
}

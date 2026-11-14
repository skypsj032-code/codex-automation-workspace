package com.church.recordmod;
public final class NotebookPolicyTest {
    private static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        String id="11111111-2222-4333-8444-555555555555";
        check(NotebookPolicy.notebookUrl("https://notebook.google.com/notebook/"+id+"?authuser=1")
            .equals("https://notebook.google.com/notebook/"+id),"store only a clean official notebook URL");
        check(NotebookPolicy.notebookUrl("https://notebooklm.google.com/notebook/"+id).contains(id),"legacy official URLs remain valid");
        check(NotebookPolicy.notebookUrl("https://notebook.google.com.evil.example/notebook/"+id).isEmpty(),"reject spoofed domains");
        check(NotebookPolicy.notebookUrl("https://notebook.google.com@evil.example/notebook/"+id).isEmpty(),"reject userinfo");
        check(NotebookPolicy.notebookUrl("http://notebook.google.com/notebook/"+id).isEmpty(),"require HTTPS");
        check(NotebookPolicy.notebookUrl("https://notebook.google.com/notebook/../admin").isEmpty(),"reject other paths");
        check(NotebookPolicy.kind("audio/mp4","녹음.m4a")==NotebookPolicy.AUDIO,"recording is audio");
        check(NotebookPolicy.kind("video/mp4","녹화.mp4")==NotebookPolicy.VIDEO,"video requires audio extraction");
        check(NotebookPolicy.kind("application/octet-stream","예배.ts")==NotebookPolicy.VIDEO,"downloaded TS is video");
        check(NotebookPolicy.kind("application/octet-stream","녹음.m4a")==NotebookPolicy.AUDIO,"audio extension fallback");
        check(NotebookPolicy.kind("image/jpeg","녹음.m4a")==NotebookPolicy.UNSUPPORTED,"do not mistake an image for audio");
        check(!NotebookPolicy.tooLarge(-1)&&!NotebookPolicy.tooLarge(200000000L)&&NotebookPolicy.tooLarge(200000001L),
            "check known file sizes against the documented source limit");
        System.out.println("NOTEBOOK_POLICY_PASS");
    }
}

package app.seirama.tv;

import android.app.Activity;
import android.widget.Button;

/** Offline guide shared by setup, settings and the account editor. No form or camera access. */
final class CameraGuide {
    static String label(){return Ui.tr("How to connect a camera");}
    private static final String[][] STEPS=Labels.options(new String[][]{
        {Labels.key("Enable ONVIF"),
            Labels.key("Connect the TV and camera to the same home network.\n\nIn the camera app on your phone, select the camera, open settings and enable ONVIF. If the option is missing, check whether your model supports ONVIF.")},
        {Labels.key("Prepare the camera account"),
            Labels.key("Find or create a username and password in the ONVIF menu on your phone. Reset them there if needed.\n\nEnter the ONVIF account on the TV. It may differ from your mobile app account.")},
        {Labels.key("Find the camera IP address"),
            Labels.key("Look under Device info or Network in your camera app, or check the list of devices on your router.\n\nEnter the local camera IP as four numbers separated by dots. Leave out http:// and the port.")},
        {Labels.key("Choose a connection and port"),
            Labels.key("Choose HTTPS if supported. For HTTP-only cameras, select local HTTP on the left. Use a trusted network because HTTP is unencrypted.\n\nUse the ONVIF port in the camera menu or manual. The default port may differ.")},
        {Labels.key("Save and check video"),
            Labels.key("Give the camera a name such as Porch. Review the details and choose Connect and save.\n\nChoose Preview to check live video. For a saved camera, select its name and View camera. TV video is muted.")},
        {Labels.key("Connection problems"),
            Labels.key("Camera unreachable? Check the IP, port and HTTPS or HTTP setting. Avoid guest Wi-Fi.\n\nAccount rejected? Check your ONVIF credentials on your phone.\n\nConnected but no video? Choose Low video quality in CCTV settings and reopen the camera.")}
    });

    static void show(Activity host){
        if(host.isFinishing() || host.isDestroyed())return;
        SettingsPage dialog=SettingsPage.builder(host).setTitle(label()).setMessage(STEPS[0][1])
                .setNegativeButton(Ui.tr("Close"),null).setPositiveButton(Ui.tr("Next"),null).show();
        page(dialog,0);
    }
    private static void page(SettingsPage dialog,int step){
        dialog.setTitle((step+1)+" / "+STEPS.length+"   ·   "+STEPS[step][0]);
        dialog.setMessage(STEPS[step][1]);
        Button previous=dialog.getButton(android.content.DialogInterface.BUTTON_NEGATIVE);
        Button next=dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        previous.setText(step==0?Ui.tr("Close"):Ui.tr("Previous"));
        next.setText(step==STEPS.length-1?Ui.tr("Done"):Ui.tr("Next"));
        previous.setOnClickListener(v->{
            if(step==0)dialog.dismiss();
            else page(dialog,step-1);
        });
        next.setOnClickListener(v->{
            if(step==STEPS.length-1)dialog.dismiss();
            else page(dialog,step+1);
        });
        next.requestFocus();
    }
}

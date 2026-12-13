package app.nestkeep.inventory;

import android.app.Activity;
import android.content.Intent;
import android.graphics.*;
import android.hardware.Camera;
import android.os.Build;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressWarnings("deprecation")
public final class ScannerActivity extends Activity implements SurfaceHolder.Callback,Camera.PreviewCallback {
    private Camera camera;private SurfaceView preview;private TextView status;private boolean completed=false,torch=false;private final AtomicBoolean decoding=new AtomicBoolean();private final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override public void onCreate(Bundle state){super.onCreate(state);FrameLayout root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);preview=new SurfaceView(this);root.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        View finder=new View(this){private final Paint paint=new Paint(3);@Override protected void onDraw(Canvas canvas){super.onDraw(canvas);paint.setColor(0xffff4500);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(5);float width=getWidth()*.8f,height=width*.65f;canvas.drawRoundRect((getWidth()-width)/2,(getHeight()-height)/2,(getWidth()+width)/2,(getHeight()+height)/2,26,26,paint);}};root.addView(finder,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(1);controls.setPadding(28,28,28,48);controls.setBackgroundColor(0xcc000000);status=new TextView(this);status.setText("Align a QR code or barcode inside the frame");status.setTextColor(Color.WHITE);status.setTextSize(17);controls.addView(status);Button light=new Button(this);light.setText("Toggle flashlight");light.setOnClickListener(v->toggleTorch());controls.addView(light);Button cancel=new Button(this);cancel.setText("Cancel scan");cancel.setOnClickListener(v->finish());controls.addView(cancel);FrameLayout.LayoutParams panel=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);root.addView(controls,panel);setContentView(root);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                controls.setPadding(28 + bars.left, 28, 28 + bars.right, 28 + bars.bottom);
            }
            return insets;
        });
        root.requestApplyInsets();
        preview.getHolder().addCallback(this);
    }
    @Override public void surfaceCreated(SurfaceHolder holder){openCamera(holder);}
    private void openCamera(SurfaceHolder holder){if(camera!=null||completed)return;try{torch=false;camera=Camera.open();Camera.Parameters settings=camera.getParameters();if(settings.getSupportedFocusModes().contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))settings.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);Camera.Size chosen=null;for(Camera.Size size:settings.getSupportedPreviewSizes())if(size.width<=1280&&(chosen==null||size.width>chosen.width))chosen=size;if(chosen!=null)settings.setPreviewSize(chosen.width,chosen.height);settings.setPreviewFormat(ImageFormat.NV21);camera.setParameters(settings);Camera.CameraInfo info=new Camera.CameraInfo();Camera.getCameraInfo(0,info);int degrees=getWindowManager().getDefaultDisplay().getRotation()*90;camera.setDisplayOrientation((info.orientation-degrees+360)%360);camera.setPreviewDisplay(holder);camera.setPreviewCallbackWithBuffer(this);Camera.Size size=camera.getParameters().getPreviewSize();for(int n=0;n<3;n++)camera.addCallbackBuffer(new byte[size.width*size.height*3/2]);camera.startPreview();}catch(Exception e){release();status.setText("Camera unavailable. Go back to enter a code or scan an image.");}}
    @Override public void onPreviewFrame(byte[] bytes, Camera source) {
        if (bytes == null || source != camera || completed || worker.isShutdown()) return;
        if (!decoding.compareAndSet(false, true)) {
            returnBuffer(source, bytes);
            return;
        }
        Camera.Size size;
        try {
            size = source.getParameters().getPreviewSize();
        } catch (RuntimeException error) {
            decoding.set(false);
            returnBuffer(source, bytes);
            return;
        }
        worker.execute(() -> {
            try {
                String value = CodeDecoder.camera(bytes, size.width, size.height);
                runOnUiThread(() -> {
                    if (completed || source != camera || isFinishing()) return;
                    completed = true;
                    setResult(RESULT_OK, new Intent().putExtra("code", value));
                    finish();
                });
            } catch (Exception ignored) {
                // The next preview frame can contain a readable code.
            } finally {
                decoding.set(false);
                returnBuffer(source, bytes);
            }
        });
    }

    private void returnBuffer(Camera source, byte[] bytes) {
        try {
            source.addCallbackBuffer(bytes);
        } catch (RuntimeException ignored) {
            // The camera may have been released while the frame was decoding.
        }
    }
    private void toggleTorch(){if(camera==null)return;try{Camera.Parameters settings=camera.getParameters();if(settings.getSupportedFlashModes()==null||!settings.getSupportedFlashModes().contains(Camera.Parameters.FLASH_MODE_TORCH)){status.setText("Flashlight is unavailable on this camera.");return;}torch=!torch;settings.setFlashMode(torch?Camera.Parameters.FLASH_MODE_TORCH:Camera.Parameters.FLASH_MODE_OFF);camera.setParameters(settings);}catch(Exception ignored){}}
    private void release(){if(camera!=null){try{camera.setPreviewCallbackWithBuffer(null);camera.stopPreview();camera.release();}catch(Exception ignored){}camera=null;}}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int w,int h){}
    @Override public void surfaceDestroyed(SurfaceHolder holder){release();}
    @Override protected void onPause(){release();super.onPause();}
    @Override protected void onResume(){super.onResume();if(preview!=null&&preview.getHolder().getSurface().isValid())openCamera(preview.getHolder());}
    @Override protected void onDestroy(){release();worker.shutdownNow();super.onDestroy();}
}

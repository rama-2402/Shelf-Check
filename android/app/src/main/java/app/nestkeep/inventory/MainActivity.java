package app.nestkeep.inventory;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.*;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.provider.Settings;
import android.util.Base64;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;

public final class MainActivity extends Activity {
    private static final int FILE_PICKER=40,SAVE_FILE=41,SCAN=42,CAMERA_PERMISSION=43,NOTIFICATION_PERMISSION=44,RECOVERY_FILE=45;
    private static final int PHOTO_CAMERA=46, PHOTO_GALLERY=47, PHOTO_PERMISSION=48;
    private static final int CAMERA_URI_PERMISSIONS = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private WebView web;private FrameLayout root;private InventoryStore store;private ValueCallback<Uri[]> fileCallback;
    private File pendingDocument;
    private boolean preparingDocument;
    private int photoToken;
    private boolean photoPending;
    private boolean photoScan;
    private File captureFile;
    private int cameraScanToken;private final ExecutorService io=Executors.newSingleThreadExecutor();
    @Override public void onCreate(Bundle state){super.onCreate(state);store=new InventoryStore(this);ReminderReceiver.channel(this);root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);setContentView(root);
        root.setOnApplyWindowInsetsListener((view,insets)->{if(Build.VERSION.SDK_INT>=30){Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());view.setPadding(bars.left,bars.top,bars.right,bars.bottom);}else view.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());return insets;});
        if(Build.VERSION.SDK_INT>=33)getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0,this::onBackPressed);
        root.requestApplyInsets();
        if(state!=null){cameraScanToken=state.getInt("cameraScanToken");String file=state.getString("pendingDocument");if(file!=null){pendingDocument=new File(getCacheDir(),file);}}
        if (state != null) {
            photoPending = state.getBoolean("photoPending");
            photoToken = state.getInt("photoToken");
            photoScan = state.getBoolean("photoScan");
            String filename = state.getString("captureFile");
            if (filename != null) captureFile = new File(PhotoCaptureProvider.directory(this), filename);
        }
        try{store.load();openApp();}catch(Exception error){showRecovery();}}
    @SuppressWarnings("SetJavaScriptEnabled") private void openApp(){
        if(web!=null)web.destroy();root.removeAllViews();web=new WebView(this);web.setBackgroundColor(Color.BLACK);root.addView(web,new FrameLayout.LayoutParams(-1,-1));WebSettings settings=web.getSettings();settings.setJavaScriptEnabled(true);settings.setDomStorageEnabled(true);settings.setAllowFileAccess(false);settings.setAllowContentAccess(true);settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setTextZoom(Math.max(100,(int)(getResources().getConfiguration().fontScale*100)));web.addJavascriptInterface(new AndroidHost(),"AndroidHost");
        web.setWebViewClient(new WebViewClient(){@Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){return true;}@Override public WebResourceResponse shouldInterceptRequest(WebView view,WebResourceRequest request){return new WebResourceResponse("text/plain","UTF-8",new ByteArrayInputStream(new byte[0]));}@Override public void onPageFinished(WebView view,String url){if(getIntent().getBooleanExtra("showReminders",false)){js("navigate('reminders')");getIntent().removeExtra("showReminders");}}});
        web.setWebChromeClient(new WebChromeClient(){@Override public void onPermissionRequest(PermissionRequest request){request.deny();}@Override public boolean onShowFileChooser(WebView view,ValueCallback<Uri[]> callback,FileChooserParams params){if(fileCallback!=null)fileCallback.onReceiveValue(null);fileCallback=callback;Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");String[] accepted=params.getAcceptTypes();if(accepted!=null&&accepted.length>0&&!accepted[0].isEmpty())picker.putExtra(Intent.EXTRA_MIME_TYPES,accepted);picker.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,params.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);try{startActivityForResult(picker,FILE_PICKER);}catch(ActivityNotFoundException e){fileCallback.onReceiveValue(null);fileCallback=null;toast("A file picker is not available on this device.");}return true;}});
        try(InputStream input=getAssets().open("index.html")){web.loadDataWithBaseURL("https://appassets.androidplatform.net/",new String(readLimited(input,4*1024*1024),StandardCharsets.UTF_8),"text/html","UTF-8",null);}catch(Exception e){toast("The app interface could not be loaded.");}}
    private void showRecovery(){new AlertDialog.Builder(this).setTitle("Inventory needs recovery").setMessage("The saved file could not be opened. It has not been changed. Restore a valid Shelf Check backup to continue.").setPositiveButton("Restore backup",(d,w)->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json"),RECOVERY_FILE)).setNegativeButton("Close",(d,w)->finish()).setCancelable(false).show();}
    private static byte[] readLimited(InputStream input,int limit)throws IOException{ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[32768];int length;while((length=input.read(buffer))!=-1){if(output.size()+length>limit)throw new IOException("File is too large.");output.write(buffer,0,length);}return output.toByteArray();}
    private void js(String script){runOnUiThread(()->{if(web!=null)web.evaluateJavascript(script,null);});}
    private void toast(String text){runOnUiThread(()->Toast.makeText(this,text,Toast.LENGTH_LONG).show());}
    private void openScanner(){if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);return;}startActivityForResult(new Intent(this,ScannerActivity.class),SCAN);}
    private void requestNotifications() {
        var prefs = getPreferences(MODE_PRIVATE);
        boolean needsPermission = Build.VERSION.SDK_INT >= 33
            && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED;
        if (needsPermission && (!prefs.getBoolean("askedForNotifications", false)
                || shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS))) {
            prefs.edit().putBoolean("askedForNotifications", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, NOTIFICATION_PERMISSION);
            return;
        }
        Intent settings = new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())
            .putExtra(Settings.EXTRA_CHANNEL_ID, ReminderReceiver.CHANNEL);
        if (needsPermission || !getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        }
        try {
            startActivity(settings);
        } catch (ActivityNotFoundException error) {
            toast("Open Shelf Check in Android Settings to manage notifications.");
        }
    }

    @Override protected void onResume() {
        super.onResume();
        io.execute(() -> ReminderReceiver.schedule(this));
        js("if (typeof view !== 'undefined' && view === 'settings' && !modal) render()");
    }

    private void prepareExport(String name, String mime, String destination, Callable<byte[]> content) {
        runOnUiThread(() -> {
            if (preparingDocument || pendingDocument != null) {
                toast("Finish saving the previous file first.");
                return;
            }
            preparingDocument = true;
            io.execute(() -> {
                File payload = new File(getCacheDir(), "export-" + UUID.randomUUID());
                try {
                    byte[] bytes = content.call();
                    if (bytes.length > InventoryStore.MAX_BYTES) throw new IOException("File exceeds 64 MB.");
                    try (FileOutputStream output = new FileOutputStream(payload)) {
                        output.write(bytes);
                    }
                    runOnUiThread(() -> chooseExportLocation(payload, name, mime, destination));
                } catch (Exception error) {
                    payload.delete();
                    runOnUiThread(() -> {
                        preparingDocument = false;
                        toast("Could not prepare this file. Check available storage and try again.");
                    });
                }
            });
        });
    }

    private void chooseExportLocation(File payload, String name, String mime, String destination) {
        preparingDocument = false;
        if (isDestroyed() || isFinishing()) {
            payload.delete();
            return;
        }
        if ("drive".equals(destination) && openDriveUpload(payload, name, mime)) return;
        pendingDocument = payload;
        try {
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType(mime)
                .putExtra(Intent.EXTRA_LOCAL_ONLY, "phone".equals(destination))
                .putExtra(Intent.EXTRA_TITLE, name.replace('/', '_').replace((char) 92, '_')), SAVE_FILE);
        } catch (RuntimeException error) {
            pendingDocument = null;
            payload.delete();
            toast("The file picker could not be opened.");
        }
    }

    private boolean openDriveUpload(File payload, String name, String mime) {
        File directory = new File(getCacheDir(), "attachments");
        directory.mkdirs();
        File[] oldUploads = directory.listFiles((dir, filename) -> filename.startsWith("drive-"));
        if (oldUploads != null) for (File old : oldUploads) {
            if (old.lastModified() < System.currentTimeMillis() - 7L * 24 * 60 * 60 * 1000) old.delete();
        }
        File upload = new File(directory, "drive-" + UUID.randomUUID());
        if (!payload.renameTo(upload)) return false;
        Uri uri = new Uri.Builder().scheme("content").authority(getPackageName() + ".attachments")
            .appendPath(upload.getName()).appendQueryParameter("name", name).appendQueryParameter("type", mime).build();
        Intent send = new Intent(Intent.ACTION_SEND).setPackage("com.google.android.apps.docs").setType(mime)
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(name, uri));
        try {
            startActivity(send);
            return true;
        } catch (ActivityNotFoundException | SecurityException error) {
            if (!upload.renameTo(payload)) {
                upload.delete();
                toast("Drive could not open the backup. Please try again.");
                return true;
            }
            toast("Choose Drive in the file picker if available, or save to your phone.");
            return false;
        }
    }

    private void pickPhoto(String source, int token, boolean scan) {
        if (photoPending) {
            js("window.nativePickedPhoto(" + token + ",null,'Finish choosing the previous photo first.')");
            return;
        }
        photoPending = true;
        photoToken = token;
        photoScan = scan;
        if ("camera".equals(source)) {
            if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(new String[]{Manifest.permission.CAMERA}, PHOTO_PERMISSION);
            } else launchPhotoCamera();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                startActivityForResult(new Intent(MediaStore.ACTION_PICK_IMAGES).setType("image/*"), PHOTO_GALLERY);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Some devices only expose images through the document picker.
            }
        }
        try {
            startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"), PHOTO_GALLERY);
        } catch (ActivityNotFoundException error) {
            finishPhoto(photoToken, null, "Gallery is unavailable on this device.");
        }
    }

    private void launchPhotoCamera() {
        try {
            File directory = PhotoCaptureProvider.directory(this);
            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Camera cache unavailable.");
            captureFile = new File(directory, UUID.randomUUID() + ".jpg");
            if (!captureFile.createNewFile()) throw new IOException("Could not create a photo file.");
            Uri uri = PhotoCaptureProvider.uri(this, captureFile.getName());
            Intent camera = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri)
                .addFlags(CAMERA_URI_PERMISSIONS);
            camera.setClipData(ClipData.newRawUri("Photo", uri));
            startActivityForResult(camera, PHOTO_CAMERA);
        } catch (IOException | RuntimeException error) {
            if (captureFile != null) captureFile.delete();
            captureFile = null;
            finishPhoto(photoToken, null, "Camera could not open. You can still pick a photo from the gallery.");
        }
    }

    private void finishPhoto(int token, String result, String message) {
        runOnUiThread(() -> {
            photoPending = false;
            js("window.nativePickedPhoto(" + token + "," + JSONObject.quote(result) + "," + JSONObject.quote(message) + ")");
        });
    }

    private void readPhotoResult(int request, int result, Intent data) {
        int token = photoToken;
        boolean scan = photoScan;
        File captured = request == PHOTO_CAMERA ? captureFile : null;
        captureFile = null;
        Uri uri = captured != null ? PhotoCaptureProvider.uri(this, captured.getName())
            : data == null ? null : data.getData();
        if (captured != null) revokeUriPermission(uri, CAMERA_URI_PERMISSIONS);
        if (result != RESULT_OK || uri == null) {
            if (captured != null) captured.delete();
            finishPhoto(token, null, null);
            return;
        }
        io.execute(() -> {
            Bitmap bitmap = null;
            try {
                bitmap = PhotoImages.decode(getContentResolver(), uri);
                String value;
                if (scan) {
                    int width = bitmap.getWidth(), height = bitmap.getHeight();
                    int[] pixels = new int[width * height];
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
                    value = CodeDecoder.argb(pixels, width, height);
                } else {
                    value = "data:image/jpeg;base64," + Base64.encodeToString(PhotoImages.jpeg(bitmap), Base64.NO_WRAP);
                }
                finishPhoto(token, value, null);
            } catch (Exception error) {
                finishPhoto(token, null, scan ? "No readable code found. Try a clearer image."
                    : "Could not open that photo. Try another image.");
            } finally {
                if (bitmap != null) bitmap.recycle();
                if (captured != null) captured.delete();
            }
        });
    }

    private void copyExport(File payload, Uri target) {
        try {
            try (InputStream input = new FileInputStream(payload);
                 OutputStream output = getContentResolver().openOutputStream(target, "wt")) {
                if (output == null) throw new IOException("The selected location could not be opened.");
                byte[] buffer = new byte[32768];
                int count;
                while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
            }
            toast("File saved to your selected location.");
        } catch (Exception error) {
            toast("Could not save the file. Please choose another location.");
        } finally {
            payload.delete();
        }
    }

    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] results){super.onRequestPermissionsResult(request,permissions,results);
        if (request == PHOTO_PERMISSION) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) launchPhotoCamera();
            else finishPhoto(photoToken, null, "Camera permission is off. You can pick a photo from the gallery.");
            return;
        }
        if(request==CAMERA_PERMISSION){if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)openScanner();else js("window.nativeScanError('Camera permission was not granted. You can scan an image or enter the code.',"+cameraScanToken+")");}if(request==NOTIFICATION_PERMISSION){ReminderReceiver.schedule(this);js("toast("+JSONObject.quote(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED?"Reminders enabled":"Notifications are off. In-app reminders remain available")+");render()");}}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putInt("cameraScanToken",cameraScanToken);
        state.putBoolean("photoPending", photoPending);
        state.putInt("photoToken", photoToken);
        state.putBoolean("photoScan", photoScan);
        if (captureFile != null) state.putString("captureFile", captureFile.getName());
        if(pendingDocument!=null){state.putString("pendingDocument",pendingDocument.getName());}}
    @Override public void onConfigurationChanged(Configuration config){super.onConfigurationChanged(config);js("if(theme==='system')applyTheme()");}
    @Override protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);if(intent.getBooleanExtra("showReminders",false))js("navigate('reminders')");}
    @Override public void onBackPressed(){if(web==null){super.onBackPressed();return;}web.evaluateJavascript("(function(){if(typeof dismissShelfPicker==='function'&&dismissShelfPicker())return true;if(modal){closeModal();return true}if(view!=='home'){goBack();return true}return false})()",value->{if(!"true".equals(value))finish();});}
    @Override protected void onDestroy(){if(fileCallback!=null)fileCallback.onReceiveValue(null);if(web!=null){web.removeJavascriptInterface("AndroidHost");web.destroy();web=null;}io.shutdown();super.onDestroy();}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if (request == PHOTO_CAMERA || request == PHOTO_GALLERY) {
            readPhotoResult(request, result, data);
            return;
        }
        if(request==FILE_PICKER&&fileCallback!=null){Uri[] uris=null;if(result==RESULT_OK&&data!=null){if(data.getClipData()!=null){int count=Math.min(data.getClipData().getItemCount(),5);uris=new Uri[count];for(int n=0;n<count;n++)uris[n]=data.getClipData().getItemAt(n).getUri();}else if(data.getData()!=null)uris=new Uri[]{data.getData()};}fileCallback.onReceiveValue(uris);fileCallback=null;}
        if(request==SCAN){if(result==RESULT_OK&&data!=null)js("window.nativeScanResult("+JSONObject.quote(data.getStringExtra("code"))+","+cameraScanToken+")");else js("window.nativeScanError('Scan cancelled. Try again or enter the code manually.',"+cameraScanToken+")");}
        if (request == SAVE_FILE) {
            File payload = pendingDocument;
            pendingDocument = null;
            if (payload != null) {
                Uri target = result == RESULT_OK && data != null ? data.getData() : null;
                if (target == null) payload.delete();
                else io.execute(() -> copyExport(payload, target));
            }
        }
        if(request==RECOVERY_FILE&&result==RESULT_OK&&data!=null){try(InputStream input=getContentResolver().openInputStream(data.getData())){JSONObject backup=new JSONObject(new String(readLimited(input,InventoryStore.MAX_BYTES),StandardCharsets.UTF_8));if(!"NestKeep".equals(backup.optString("app"))||backup.optInt("version")!=2)throw new IOException();store.save(backup.toString());openApp();}catch(Exception e){toast("That backup could not be restored. Your original file was kept.");showRecovery();}}
    }
    public final class AndroidHost {
        @JavascriptInterface public String createStorageLabel(String code, String title, String path) {
            try {
                return StorageLabels.create(code, title, path);
            } catch (Exception error) {
                return "";
            }
        }
        @JavascriptInterface public String loadState(){return store.load();}
        @JavascriptInterface public void saveState(String json){store.save(json);io.execute(() -> ReminderReceiver.schedule(MainActivity.this));}
        @JavascriptInterface public boolean isSystemDark(){return (getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES;}
        @JavascriptInterface public void systemBars(boolean dark){runOnUiThread(()->{root.setBackgroundColor(dark?Color.BLACK:Color.rgb(250,251,252));if(Build.VERSION.SDK_INT>=30)getWindow().getInsetsController().setSystemBarsAppearance(dark?0:WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS,WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);});}
        @JavascriptInterface public boolean notificationsEnabled(){return ReminderReceiver.canNotify(MainActivity.this);}
        @JavascriptInterface public void enableNotifications(){runOnUiThread(()->requestNotifications());}
        @JavascriptInterface public void scanCode(int token){runOnUiThread(()->{cameraScanToken=token;openScanner();});}
        @JavascriptInterface public void copyText(String text){runOnUiThread(()->((ClipboardManager)getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText(getString(R.string.app_name) + " backup",text)));}
        @JavascriptInterface public void saveDocument(String name, String mime, String base64) {
            if (base64.length() > InventoryStore.MAX_BYTES * 1.4) throw new IllegalArgumentException("File too large");
            prepareExport(name, mime, "picker", () -> Base64.decode(base64, Base64.DEFAULT));
        }

        @JavascriptInterface public void saveBackup(String name, String json, String destination) {
            if (json.length() > InventoryStore.MAX_BYTES) throw new IllegalArgumentException("Backup too large");
            prepareExport(name, "application/json", destination, () -> json.getBytes(StandardCharsets.UTF_8));
        }

        @JavascriptInterface public void testNotification() {
            runOnUiThread(() -> {
                if (!ReminderReceiver.postTest(MainActivity.this)) {
                    toast("Enable notifications for Shelf Check and try again.");
                }
            });
        }

        @JavascriptInterface public void shareFeedback(String message) {
            if (message.trim().isEmpty() || message.length() > 2500) return;
            runOnUiThread(() -> {
                String version;
                try {
                    version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                } catch (PackageManager.NameNotFoundException error) {
                    version = "?";
                }
                String report = "Shelf Check " + version + " / Android " + Build.VERSION.RELEASE
                    + " (API " + Build.VERSION.SDK_INT + ")\n\n" + message;
                Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, "Shelf Check test feedback").putExtra(Intent.EXTRA_TEXT, report);
                startActivity(Intent.createChooser(share, "Share test feedback"));
            });
        }
        @JavascriptInterface public void openDocument(String name,String mime,String base64){io.execute(()->{try{File directory=new File(getCacheDir(),"attachments");directory.mkdirs();File file=new File(directory,UUID.randomUUID().toString());try(FileOutputStream out=new FileOutputStream(file)){out.write(Base64.decode(base64,Base64.DEFAULT));}Uri uri=new Uri.Builder().scheme("content").authority("app.nestkeep.inventory.attachments").appendPath(file.getName()).appendQueryParameter("name",name).appendQueryParameter("type",mime).build();runOnUiThread(()->{try{startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(ActivityNotFoundException e){toast("Install an app that can open this file, or use Download.");}});}catch(Exception e){toast("Could not open this attachment.");}});}
        @JavascriptInterface public void choosePhoto(String source, int token, boolean scan) {
            runOnUiThread(() -> pickPhoto(source, token, scan));
        }
    }
}

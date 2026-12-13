package app.nestkeep.inventory;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

final class PhotoImages {
    private static final int MAX_EDGE = 1600;
    private static final int MAX_JPEG_BYTES = 950_000;

    private PhotoImages() {}

    static Bitmap decode(ContentResolver resolver, Uri uri) throws IOException {
        if (Build.VERSION.SDK_INT >= 28) {
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri), (decoder, info, source) -> {
                int width = info.getSize().getWidth();
                int height = info.getSize().getHeight();
                float scale = Math.min(1f, MAX_EDGE / (float) Math.max(width, height));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                decoder.setTargetSize(Math.max(1, Math.round(width * scale)), Math.max(1, Math.round(height * scale)));
            });
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, options);
        }
        if (options.outWidth <= 0 || options.outHeight <= 0) throw new IOException("Image is unreadable.");
        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > MAX_EDGE) options.inSampleSize *= 2;
        Bitmap bitmap;
        try (InputStream input = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (bitmap == null) throw new IOException("Image is unreadable.");
        return orientLegacyImage(resolver, uri, bitmap);
    }

    private static Bitmap orientLegacyImage(ContentResolver resolver, Uri uri, Bitmap bitmap) {
        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) return bitmap;
            int orientation = new ExifInterface(input).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            Matrix transform = new Matrix();
            switch (orientation) {
                case 2 -> transform.setScale(-1, 1);
                case 3 -> transform.setRotate(180);
                case 4 -> transform.setScale(1, -1);
                case 5 -> { transform.setRotate(90); transform.postScale(-1, 1); }
                case 6 -> transform.setRotate(90);
                case 7 -> { transform.setRotate(-90); transform.postScale(-1, 1); }
                case 8 -> transform.setRotate(-90);
                default -> { return bitmap; }
            }
            Bitmap rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), transform, true);
            if (rotated != bitmap) bitmap.recycle();
            return rotated;
        } catch (IOException error) {
            return bitmap;
        }
    }

    static byte[] jpeg(Bitmap bitmap) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        for (int quality = 87; quality >= 47; quality -= 10) {
            output.reset();
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, quality, output)) break;
            if (output.size() <= MAX_JPEG_BYTES) return output.toByteArray();
        }
        throw new IOException("Could not prepare a photo within the size limit.");
    }
}

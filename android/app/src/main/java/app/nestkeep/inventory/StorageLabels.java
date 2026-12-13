package app.nestkeep.inventory;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.Base64;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import java.io.ByteArrayOutputStream;
import java.util.EnumMap;

final class StorageLabels {
    private static final int QR_SIZE = 512;
    private static final int WIDTH = 640;

    private StorageLabels() {}

    static BitMatrix qrMatrix(String code) throws WriterException {
        if (!code.matches("SCH1:[LI]:[0-9A-F]{32}")) throw new IllegalArgumentException("Invalid label code");
        EnumMap<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 4);
        return new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, QR_SIZE, QR_SIZE, hints);
    }

    static String create(String code, String title, String path) throws WriterException {
        BitMatrix matrix = qrMatrix(code);
        Bitmap image = Bitmap.createBitmap(WIDTH, 656, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(image);
            canvas.drawColor(Color.WHITE);
            TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(Color.BLACK);
            text.setTextAlign(Paint.Align.CENTER);
            text.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            text.setTextSize(37);
            drawLine(canvas, text, title, 64);
            text.setTypeface(Typeface.DEFAULT);
            text.setTextSize(23);
            if (!path.trim().isEmpty()) drawLine(canvas, text, path, 103);
            drawMatrix(canvas, matrix, (WIDTH - QR_SIZE) / 2, 109);
            text.setTextSize(18);
            drawLine(canvas, text, "Scan in Shelf Check", 629);

            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            if (!image.compress(Bitmap.CompressFormat.PNG, 100, bytes)) throw new IllegalStateException("Unable to encode label");
            return "data:image/png;base64," + Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP);
        } finally {
            image.recycle();
        }
    }

    private static void drawLine(Canvas canvas, TextPaint text, String value, int baseline) {
        String clean = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        CharSequence caption = TextUtils.ellipsize(clean, text, WIDTH - 64, TextUtils.TruncateAt.END);
        canvas.drawText(caption.toString(), WIDTH / 2f, baseline, text);
    }

    private static void drawMatrix(Canvas canvas, BitMatrix matrix, int left, int top) {
        Paint ink = new Paint();
        ink.setColor(Color.BLACK);
        Rect rect = new Rect();
        for (int y = 0; y < matrix.getHeight(); y++) {
            int x = 0;
            while (x < matrix.getWidth()) {
                if (!matrix.get(x, y)) {
                    x++;
                    continue;
                }
                int start = x++;
                while (x < matrix.getWidth() && matrix.get(x, y)) x++;
                rect.set(left + start, top + y, left + x, top + y + 1);
                canvas.drawRect(rect, ink);
            }
        }
    }
}

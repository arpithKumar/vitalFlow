package com.vitalflow.app.utils;

import android.annotation.SuppressLint;
import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
//noinspection ExifInterface: the platform class reads streams reliably from API 24 (the app starts at 26)
import android.media.ExifInterface;
import android.net.Uri;

import java.io.IOException;
import java.io.InputStream;

public class BitmapUtils {

    public static Bitmap decodeSampledBitmap(ContentResolver resolver, Uri uri, int reqWidth, int reqHeight) throws IOException {
        InputStream is = resolver.openInputStream(uri);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeStream(is, null, options);
        is.close();

        int inSampleSize = 1;
        if (options.outHeight > reqHeight || options.outWidth > reqWidth) {
            final int halfHeight = options.outHeight / 2;
            final int halfWidth = options.outWidth / 2;
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth)
                inSampleSize *= 2;
        }

        options.inJustDecodeBounds = false;
        options.inSampleSize = inSampleSize;
        InputStream is2 = resolver.openInputStream(uri);
        Bitmap bitmap = BitmapFactory.decodeStream(is2, null, options);
        is2.close();
        return bitmap;
    }

    /**
     * As {@link #decodeSampledBitmap}, turned the right way up: applies the photo's EXIF orientation,
     * including the mirrored ones front cameras often write (otherwise a selfie shows mirrored).
     */
    // The platform ExifInterface reads streams reliably from API 24; the app starts at 26.
    @SuppressLint("ExifInterface")
    public static Bitmap decodeUpright(ContentResolver resolver, Uri uri, int reqWidth, int reqHeight) throws IOException {
        Bitmap bitmap = decodeSampledBitmap(resolver, uri, reqWidth, reqHeight);
        if (bitmap == null) return null;
        int orientation = ExifInterface.ORIENTATION_NORMAL;
        try (InputStream in = resolver.openInputStream(uri)) {
            if (in != null) {
                orientation = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL);
            }
        } catch (IOException e) {
            orientation = ExifInterface.ORIENTATION_NORMAL;
        }
        Matrix m = uprightMatrix(orientation);
        if (m == null) return bitmap;
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), m, true);
    }

    /** The turn and/or flip that puts an image with this EXIF orientation upright; null when none. */
    @SuppressLint("ExifInterface")
    static Matrix uprightMatrix(int orientation) {
        Matrix m = new Matrix();
        switch (orientation) {
            case ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1, 1);
            case ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180);
            case ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1, -1);
            case ExifInterface.ORIENTATION_TRANSPOSE -> {
                m.setRotate(90);
                m.postScale(-1, 1);
            }
            case ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90);
            case ExifInterface.ORIENTATION_TRANSVERSE -> {
                m.setRotate(-90);
                m.postScale(-1, 1);
            }
            case ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(270);
            default -> {
                return null;
            }
        }
        return m;
    }
}

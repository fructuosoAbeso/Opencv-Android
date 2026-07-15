package es.ua.eps.opencv;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.SeekBar;
import androidx.appcompat.app.AppCompatActivity;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageAnalysis;
import androidx.camera.core.ImageProxy;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import com.google.common.util.concurrent.ListenableFuture;
import org.opencv.android.OpenCVLoader;
import org.opencv.android.Utils;
import org.opencv.core.Core;
import org.opencv.core.CvType;
import org.opencv.core.Mat;
import org.opencv.core.Size;
import org.opencv.imgproc.Imgproc;
import java.nio.ByteBuffer;

public class MainActivity extends AppCompatActivity {
    private PreviewView previewView;
    private ImageView processedImageView;
    private boolean isCannyEnabled = false;

    // Variables de configuración de filtros
    private int blurValue = 1;
    private int edgeThreshold = 100;
    private int gradientAperture = 3;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);
        OpenCVLoader.initLocal();

        previewView = findViewById(R.id.previewView);
        processedImageView = findViewById(R.id.processedImageView);
        Button btnStart = findViewById(R.id.btnStart);

        btnStart.setOnClickListener(v -> {
            isCannyEnabled = !isCannyEnabled;
            btnStart.setText(isCannyEnabled ? "Stop" : "Start");
            if (!isCannyEnabled) processedImageView.setImageBitmap(null);
        });

        setupSeekBar(R.id.seekBlur);
        setupSeekBar(R.id.seekEdge);
        setupSeekBar(R.id.seekGradient);

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            startCamera();
        } else {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.CAMERA}, 10);
        }
    }

    private void setupSeekBar(int id) {
        SeekBar sb = findViewById(id);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (id == R.id.seekBlur) {
                    int val = (p <= 0) ? 1 : p;
                    blurValue = (val % 2 == 0) ? val + 1 : val;
                } else if (id == R.id.seekEdge) {
                    edgeThreshold = p;
                } else if (id == R.id.seekGradient) {
                    gradientAperture = (p * 2) + 3;
                }
            }
            @Override public void onStartTrackingTouch(SeekBar s) {}
            @Override public void onStopTrackingTouch(SeekBar s) {}
        });
    }

    private void startCamera() {
        ListenableFuture<ProcessCameraProvider> providerFuture = ProcessCameraProvider.getInstance(this);
        providerFuture.addListener(() -> {
            try {
                ProcessCameraProvider provider = providerFuture.get();
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(previewView.getSurfaceProvider());

                ImageAnalysis analysis = new ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build();

                analysis.setAnalyzer(ContextCompat.getMainExecutor(this), image -> {
                    if (!isCannyEnabled) {
                        image.close();
                        return;
                    }

                    try {
                        Mat mat = imageProxyToMat(image);

                        // Corregir orientación (ajusta ROTATE_90 si es necesario)
                        Core.rotate(mat, mat, Core.ROTATE_90_CLOCKWISE);

                        Imgproc.cvtColor(mat, mat, Imgproc.COLOR_RGBA2GRAY);
                        Imgproc.GaussianBlur(mat, mat, new Size(blurValue, blurValue), 0);
                        Imgproc.Canny(mat, mat, edgeThreshold, edgeThreshold * 2.0, gradientAperture, false);

                        Bitmap bitmap = Bitmap.createBitmap(mat.cols(), mat.rows(), Bitmap.Config.ARGB_8888);
                        Utils.matToBitmap(mat, bitmap);
                        runOnUiThread(() -> processedImageView.setImageBitmap(bitmap));
                    } catch (Exception e) { e.printStackTrace(); }
                    finally { image.close(); }
                });
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis);
            } catch (Exception e) { e.printStackTrace(); }
        }, ContextCompat.getMainExecutor(this));
    }

    private Mat imageProxyToMat(ImageProxy image) {
        ByteBuffer yBuffer = image.getPlanes()[0].getBuffer();
        int ySize = yBuffer.remaining();
        byte[] nv21 = new byte[ySize + (image.getWidth() * image.getHeight() / 2)];
        yBuffer.get(nv21, 0, ySize);
        ByteBuffer vBuffer = image.getPlanes()[2].getBuffer();
        vBuffer.get(nv21, ySize, vBuffer.remaining());
        Mat mYuv = new Mat(image.getHeight() + image.getHeight() / 2, image.getWidth(), CvType.CV_8UC1);
        mYuv.put(0, 0, nv21);
        Mat mRGBA = new Mat();
        Imgproc.cvtColor(mYuv, mRGBA, Imgproc.COLOR_YUV2RGBA_NV21);
        return mRGBA;
    }
}
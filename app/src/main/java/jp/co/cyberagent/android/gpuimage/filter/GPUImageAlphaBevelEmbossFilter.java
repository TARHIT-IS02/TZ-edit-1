package jp.co.cyberagent.android.gpuimage.filter;

import android.opengl.GLES20;

/**
 * GPU Alpha-Bevel Emboss Relief shader for Text, Shapes, and Vector Layers.
 * Evaluates a multi-ring smoothed alpha heightfield on GPU, computes isotropic 3x3 Scharr
 * normals + Blinn-Phong specular highlights & shaded relief with TPDF micro-dither and
 * clean anti-aliased silhouettes.
 */
public class GPUImageAlphaBevelEmbossFilter extends GPUImage3x3TextureSamplingFilter {

    public static final String ALPHA_BEVEL_FRAGMENT_SHADER = "" +
            "precision highp float;\n" +
            "uniform sampler2D inputImageTexture;\n" +
            "uniform highp float intensity;\n" +
            "uniform highp vec2 lightDir;\n" +
            "uniform highp float ambient;\n" +
            "uniform highp float specular;\n" +
            "uniform highp float hardness;\n" +
            "uniform highp vec2 texelSize;\n" +
            "\n" +
            "varying highp vec2 textureCoordinate;\n" +
            "varying highp vec2 leftTextureCoordinate;\n" +
            "varying highp vec2 rightTextureCoordinate;\n" +
            "varying highp vec2 topTextureCoordinate;\n" +
            "varying highp vec2 topLeftTextureCoordinate;\n" +
            "varying highp vec2 topRightTextureCoordinate;\n" +
            "varying highp vec2 bottomTextureCoordinate;\n" +
            "varying highp vec2 bottomLeftTextureCoordinate;\n" +
            "varying highp vec2 bottomRightTextureCoordinate;\n" +
            "\n" +
            "highp float smoothAlphaHeight(highp vec2 uv) {\n" +
            "    // Corner-preserving coverage height (Skia-style crisp edge, minimal blur)\n" +
            "    highp vec2 d = texelSize * 0.65;\n" +
            "    highp float ac = texture2D(inputImageTexture, clamp(uv, 0.0, 1.0)).a;\n" +
            "    highp float a = ac * 0.64;\n" +
            "    a += texture2D(inputImageTexture, clamp(uv + vec2(d.x, 0.0), 0.0, 1.0)).a * 0.09;\n" +
            "    a += texture2D(inputImageTexture, clamp(uv - vec2(d.x, 0.0), 0.0, 1.0)).a * 0.09;\n" +
            "    a += texture2D(inputImageTexture, clamp(uv + vec2(0.0, d.y), 0.0, 1.0)).a * 0.09;\n" +
            "    a += texture2D(inputImageTexture, clamp(uv - vec2(0.0, d.y), 0.0, 1.0)).a * 0.09;\n" +
            "    highp float clampedA = clamp(a, 0.0, 1.0);\n" +
            "    return (clampedA <= 0.0001) ? 0.0 : pow(clampedA, 0.78);\n" +
            "}\n" +
            "highp float tpdfDither(highp vec2 uv) {\n" +
            "    // Filament/Jimenez interleaved gradient noise (Adreno highp safe)\n" +
            "    highp vec2 px = gl_FragCoord.xy + uv * 0.001;\n" +
            "    highp float ign = fract(52.9829189 * fract(dot(px, vec2(0.06711056, 0.00583715))));\n" +
            "    return (ign - 0.5) * (0.85 / 255.0);\n" +
            "}\n" +
            "highp float dGgxBevel(highp float ndh, highp float roughness) {\n" +
            "    highp float r = max(roughness, 0.089);\n" +
            "    highp float a = r * r;\n" +
            "    highp float a2 = a * a;\n" +
            "    highp float d = (ndh * a2 - ndh) * ndh + 1.0;\n" +
            "    return a2 / max(3.14159265 * d * d, 0.0001);\n" +
            "}\n" +
            "\n" +
            "void main() {\n" +
            "    highp float centerA = texture2D(inputImageTexture, textureCoordinate).a;\n" +
            "    if (centerA <= 0.002) {\n" +
            "        gl_FragColor = vec4(0.0);\n" +
            "        return;\n" +
            "    }\n" +
            "    highp float hL  = smoothAlphaHeight(leftTextureCoordinate);\n" +
            "    highp float hR  = smoothAlphaHeight(rightTextureCoordinate);\n" +
            "    highp float hT  = smoothAlphaHeight(topTextureCoordinate);\n" +
            "    highp float hB  = smoothAlphaHeight(bottomTextureCoordinate);\n" +
            "    highp float hTL = smoothAlphaHeight(topLeftTextureCoordinate);\n" +
            "    highp float hTR = smoothAlphaHeight(topRightTextureCoordinate);\n" +
            "    highp float hBL = smoothAlphaHeight(bottomLeftTextureCoordinate);\n" +
            "    highp float hBR = smoothAlphaHeight(bottomRightTextureCoordinate);\n" +
            "\n" +
            "    highp float gx = ((hTR + hBR - hTL - hBL) * 3.0 + (hR - hL) * 10.0) / 32.0;\n" +
            "    highp float gy = ((hBL + hBR - hTL - hTR) * 3.0 + (hB - hT) * 10.0) / 32.0;\n" +
            "    highp float slope = length(vec2(gx, gy));\n" +
            "    if (slope <= 0.0005) {\n" +
            "        gl_FragColor = vec4(0.0);\n" +
            "        return;\n" +
            "    }\n" +
            "    highp float bevelSlope = clamp(slope * (1.8 + hardness * 2.2), 0.0, 1.0);\n" +
            "    highp vec3 N = normalize(vec3(-gx * 2.5, -gy * 2.5, mix(1.0, 0.35, hardness)));\n" +
            "    highp float lz = mix(0.70, 0.55, clamp(hardness, 0.0, 1.0));\n" +
            "    highp vec3 L = normalize(vec3(lightDir.x, lightDir.y, lz));\n" +
            "    highp vec3 H = normalize(L + vec3(0.0, 0.0, 1.0));\n" +
            "\n" +
            "    highp float nDotL = dot(N, L);\n" +
            "    highp float relief = (nDotL - (0.38 - ambient * 0.22)) * bevelSlope * intensity;\n" +
            "    highp float ndoth = max(dot(N, H), 0.0);\n" +
            "    highp float rough = mix(0.46, 0.14, clamp(hardness, 0.0, 1.0));\n" +
            "    highp float ndv = max(N.z, 0.04);\n" +
            "    highp float fresnel = 0.04 + 0.96 * pow(clamp(1.0 - ndv, 0.0, 1.0), 5.0);\n" +
            "    highp float specAmt = min(dGgxBevel(ndoth, rough) * (0.14 + fresnel * 0.65), 2.5) * specular * bevelSlope;\n" +
            "\n" +
            "    highp float net = relief + specAmt * 0.85;\n" +
            "    highp float edgeMask = smoothstep(0.005, 0.16, centerA);\n" +
            "    highp float outRgbScalar = (net >= 0.0) ? 1.0 : 0.0;\n" +
            "    highp float outAlpha = clamp(abs(net) * 0.92 * edgeMask + max(tpdfDither(textureCoordinate), 0.0) * 0.25, 0.0, 0.94);\n" +
            "    highp float finalA = outAlpha * centerA;\n" +
            "    gl_FragColor = vec4(vec3(outRgbScalar * finalA), finalA);\n" +
            "}\n";

    private float intensity = 1f;
    private float lightAngle = 135f;
    private float ambient = 0.65f;
    private float specular = 0.45f;
    private float hardness = 0.5f;
    private float bevelSize = 2.0f;

    private int locIntensity = -1, locLightDir = -1, locAmbient = -1, locSpecular = -1, locHardness = -1, locTexelSize = -1;

    public GPUImageAlphaBevelEmbossFilter() {
        super(ALPHA_BEVEL_FRAGMENT_SHADER);
    }

    public void configure(float intensity, float lightAngle, float ambient, float specular, float hardness, float bevelSize) {
        this.intensity = intensity;
        this.lightAngle = lightAngle;
        this.ambient = ambient;
        this.specular = specular;
        this.hardness = hardness;
        this.bevelSize = Math.max(0.8f, bevelSize);
    }

    @Override
    public void onInit() {
        super.onInit();
        locIntensity = GLES20.glGetUniformLocation(getProgram(), "intensity");
        locLightDir = GLES20.glGetUniformLocation(getProgram(), "lightDir");
        locAmbient = GLES20.glGetUniformLocation(getProgram(), "ambient");
        locSpecular = GLES20.glGetUniformLocation(getProgram(), "specular");
        locHardness = GLES20.glGetUniformLocation(getProgram(), "hardness");
        locTexelSize = GLES20.glGetUniformLocation(getProgram(), "texelSize");
    }

    @Override
    public void onInitialized() {
        super.onInitialized();
        if (locIntensity >= 0) setFloat(locIntensity, intensity);
        double rad = Math.toRadians(lightAngle);
        if (locLightDir >= 0) setFloatVec2(locLightDir, new float[]{(float) Math.cos(rad), (float) Math.sin(rad)});
        if (locAmbient >= 0) setFloat(locAmbient, ambient);
        if (locSpecular >= 0) setFloat(locSpecular, specular);
        if (locHardness >= 0) setFloat(locHardness, hardness);
        setLineSize(bevelSize);
    }

    @Override
    public void onOutputSizeChanged(int width, int height) {
        super.onOutputSizeChanged(width, height);
        if (locTexelSize >= 0) {
            setFloatVec2(locTexelSize, new float[]{bevelSize / Math.max(1, width), bevelSize / Math.max(1, height)});
        }
        setLineSize(bevelSize);
    }
}

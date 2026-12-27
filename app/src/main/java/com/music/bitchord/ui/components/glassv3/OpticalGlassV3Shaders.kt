/*
 * Wave Glass — ChordPlay's AGSL Optical Glass Shader.
 *
 * NOTICE FOR FORKS & DERIVATIVES:
 * If you copy, port, or redistribute this Wave Glass shader or surface style
 * in a fork or derivative project, you MUST keep its user-facing name as
 * "Wave Glass" and must not rename or rebrand it.
 */
package com.music.bitchord.ui.components.glassv3

import org.intellij.lang.annotations.Language

/**
 * AGSL runtime shader implementing the 5-layer Optical Liquid Glass v3 model:
 *
 * 1. **Snell edge refraction** — bends backdrop pixels inward across the outer
 *    curved bevel using a rounded-box SDF and circular bullnose profile.
 * 2. **Volumetric subsurface tint** — feathers active-state color inward by SDF
 *    depth so the glass rim stays optically crisp and neutral.
 * 3. **Internal meniscus scatter & concave top occlusion** — broad velvety light
 *    pooling inside the bottom glass thickness balanced by subtle top shading.
 * 4. **Frosted bullnose bevel band** — tactile milky edge wall for stacked
 *    capsule rows (`ref_3`).
 * 5. **3D normal-driven dual-peak speculars & dark Fresnel flanks** — razor-thin
 *    white specular peaks strictly on the top/bottom curvature, transitioning
 *    smoothly into dark grazing-angle Fresnel edges along the left/right flanks.
 */
@Language("AGSL")
internal const val OpticalGlassV3ShaderString = """
uniform shader content;

uniform float2 size;
uniform float2 offset;
uniform float4 cornerRadii; // topLeft, topRight, bottomRight, bottomLeft
uniform float bevelWidth;
uniform float refractionAmount;
uniform float dispersion;
uniform float frostBevelStrength;
uniform float specularStrength;
uniform float meniscusStrength;
uniform float fresnelStrength;
uniform float bodyTintAlpha;
uniform float4 tintColor; // straight RGB + alpha
uniform float tintFeather;
uniform float tintDirectional; // 0 = uniform core, 1 = left-weighted gradient (ref_3)

float radiusAt(float2 p, float4 radii) {
    if (p.x >= 0.0) {
        return (p.y <= 0.0) ? radii.y : radii.z;
    } else {
        return (p.y <= 0.0) ? radii.x : radii.w;
    }
}

float sdRoundedRect(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - (halfSize - float2(r));
    float outside = length(max(q, 0.0)) - r;
    float inside = min(max(q.x, q.y), 0.0);
    return outside + inside;
}

float2 gradSdRoundedRect(float2 p, float2 halfSize, float r) {
    float2 q = abs(p) - (halfSize - float2(r));
    if (q.x >= 0.0 || q.y >= 0.0) {
        float2 m = max(q, 0.0);
        float len = length(m);
        if (len < 1e-4) {
            return float2(0.0, (p.y >= 0.0) ? 1.0 : -1.0);
        }
        float2 s = float2((p.x >= 0.0) ? 1.0 : -1.0, (p.y >= 0.0) ? 1.0 : -1.0);
        return s * (m / len);
    }
    float gradX = step(q.y, q.x);
    float2 s = float2((p.x >= 0.0) ? 1.0 : -1.0, (p.y >= 0.0) ? 1.0 : -1.0);
    return s * float2(gradX, 1.0 - gradX);
}

float circleMap(float x) {
    float c = clamp(x, 0.0, 1.0);
    return 1.0 - sqrt(max(0.0, 1.0 - c * c));
}

half4 main(float2 coord) {
    float2 halfSize = max(size * 0.5, float2(1.0));
    float2 p = (coord + offset) - halfSize;
    float rawRadius = radiusAt(p, cornerRadii);
    float radius = min(rawRadius, min(halfSize.x, halfSize.y));

    float sd = sdRoundedRect(p, halfSize, radius);
    float depth = max(-sd, 0.0);

    float bw = max(bevelWidth, 1.0);
    float t = clamp(1.0 - depth / bw, 0.0, 1.0);

    // Smooth radial normal blended slightly near the interior to eliminate seam lines.
    float gradRadius = min(max(radius * 1.08, 1.0), min(halfSize.x, halfSize.y));
    float2 sdfGrad = gradSdRoundedRect(p, halfSize, gradRadius);
    float radialLen = length(p);
    float2 radialDir = (radialLen > 1e-4) ? (p / radialLen) : float2(0.0, 1.0);
    float2 grad = normalize(sdfGrad + radialDir * (0.06 * (1.0 - t)));

    // ---- 1. Snell curved-bevel refraction (+ subtle micro-dispersion) ----
    float bevelCurve = circleMap(t);
    float2 refractDir = grad * (bevelCurve * refractionAmount);
    // Subtle central convexity so clear lenses feel gently domed even near the center.
    float2 domeOffset = radialDir * (0.025 * refractionAmount * (1.0 - t));
    float2 sampleCoord = coord - refractDir - domeOffset;

    half4 base;
    if (dispersion > 0.001 && t > 0.02) {
        float2 disp = grad * (dispersion * bevelCurve * 1.6);
        half4 rSample = content.eval(sampleCoord + disp);
        half4 gSample = content.eval(sampleCoord);
        half4 bSample = content.eval(sampleCoord - disp);
        base = half4(rSample.r, gSample.g, bSample.b, 1.0);
    } else {
        base = content.eval(sampleCoord);
    }
    float3 rgb = clamp(float3(base.rgb), 0.0, 1.0);

    // Very subtle neutral cool glass body density (keeps interior crisp and luminous).
    float3 clearBodyColor = mix(float3(0.08, 0.14, 0.17), float3(0.95, 0.98, 1.0), 0.25);
    rgb = mix(rgb, mix(rgb, clearBodyColor, 0.22), bodyTintAlpha);

    // ---- 2. Volumetric subsurface active tint (feathered inward by SDF depth) ----
    if (tintColor.a > 0.001) {
        float feather = max(tintFeather, 1.0);
        float coreMask = smoothstep(0.0, feather, depth);
        float u = clamp((p.x + halfSize.x) / max(size.x, 1.0), 0.0, 1.0);
        float dirWeight = mix(1.0, mix(1.0, 0.34, smoothstep(0.18, 0.88, u)), tintDirectional);
        // Slightly richer core translucency, crisp neutral bevel rim.
        float tintAmt = clamp(tintColor.a * coreMask * dirWeight, 0.0, 0.92);
        rgb = mix(rgb, tintColor.rgb, tintAmt);
    }

    // ---- 3. Broad internal meniscus scatter & concave top occlusion ----
    float botFace = max(0.0, grad.y);
    float topFace = max(0.0, -grad.y);
    float innerZone = (depth - bw * 0.30) / max(bw * 0.56, 1.0);
    float innerBell = exp(-(innerZone * innerZone));
    float broadBotMeniscus = innerBell * pow(max(botFace, 1e-4), 1.08) * meniscusStrength;
    // Soft luminous bottom-center scatter just like ref_1 and ref_2.
    rgb += float3(0.88, 0.95, 1.0) * (broadBotMeniscus * 0.42);

    // Subtle concave inner shadow along the upper curvature for thick convex volume.
    float topZone = (depth - bw * 0.28) / max(bw * 0.48, 1.0);
    float topShadowBell = exp(-(topZone * topZone)) * pow(max(topFace, 1e-4), 1.15) * meniscusStrength;
    rgb *= (1.0 - clamp(topShadowBell * 0.16, 0.0, 0.22));

    // ---- 4. Frosted bullnose bevel wall (ref_3 capsules) ----
    if (frostBevelStrength > 0.001) {
        // Thick milky glass edge band that wraps softly around the entire capsule.
        float wallBand = smoothstep(0.28, 0.92, t);
        // Secondary soft inner catch-ridge where the bevel curves into the flat face.
        float lipZ = (t - 0.38) / 0.18;
        float innerLip = exp(-(lipZ * lipZ)) * 0.35;
        float milky = (wallBand * 0.46 + innerLip) * frostBevelStrength;
        rgb = mix(rgb, float3(0.95, 0.97, 0.99), clamp(milky, 0.0, 0.62));
        // Gentle cool underside shade inside the thick bevel lip.
        float lipShadeZ = (t - 0.62) / 0.16;
        float bevelLipShade = exp(-(lipShadeZ * lipShadeZ)) * frostBevelStrength * 0.12;
        rgb *= (1.0 - bevelLipShade);
    }

    // ---- 5. 3D normal-driven dual-peak speculars & dark Fresnel flanks ----
    float theta = t * 1.44;
    float3 N = normalize(float3(grad * sin(theta), cos(theta)));
    float3 Ltop = normalize(float3(-0.08, -0.92, 0.38));
    float3 Lbot = normalize(float3(0.05, 0.94, 0.34));
    float ndlTop = max(0.0, dot(N, Ltop));
    float ndlBot = max(0.0, dot(N, Lbot));

    // Razor-thin specular ring tucked ~1px inside the dark outer silhouette.
    float rimPeakPos = mix(0.90, 0.87, clamp(frostBevelStrength, 0.0, 1.0));
    float rimPeakWidth = mix(0.052, 0.085, clamp(frostBevelStrength, 0.0, 1.0));
    float rimZ = (t - rimPeakPos) / rimPeakWidth;
    float sharpRim = exp(-(rimZ * rimZ));

    float topArc = pow(max(topFace, 1e-4), 1.55) * 0.92 + pow(max(ndlTop, 1e-4), 5.0) * 0.30;
    float botArc = pow(max(botFace, 1e-4), 1.42) * 1.08 + pow(max(ndlBot, 1e-4), 5.0) * 0.36;
    float specDirectional = clamp(topArc + botArc, 0.0, 1.25);

    // Subtle secondary inner filament reflection inside the bevel curve (ref_2).
    float filZ = (t - 0.66) / 0.06;
    float innerFilament = exp(-(filZ * filZ)) * (topArc * 0.22 + botArc * 0.28);

    // Dark Fresnel grazing flanks where specular tapers away (left & right curved ends).
    float flankWeight = clamp(1.0 - specDirectional * 0.88, 0.0, 1.0);
    float fresnelBand = smoothstep(0.60, 0.985, t) * pow(max(flankWeight, 1e-4), 1.15);
    float outerHairline = smoothstep(0.945, 1.0, t);

    // Darken grazing flanks and outermost 1px contact edge first.
    float flankDarken = fresnelBand * fresnelStrength * 0.62;
    rgb *= (1.0 - clamp(flankDarken, 0.0, 0.72));
    rgb *= (1.0 - clamp(outerHairline * fresnelStrength * 0.48, 0.0, 0.56));

    // Layer crisp dual-peak white specular highlights on top/bottom curves.
    float specAmount = (sharpRim * specDirectional * 0.94 + innerFilament * 0.50) * specularStrength;
    rgb += float3(0.97, 0.99, 1.0) * clamp(specAmount, 0.0, 1.0);

    // Subtle crisp corner glint right along top-left & bottom-right bevel transition.
    float glintDot = max(0.0, dot(N, normalize(float3(-0.45, -0.78, 0.43))));
    float glint = pow(max(glintDot, 1e-4), 14.0) * sharpRim * specularStrength * 0.22;
    rgb += float3(1.0, 1.0, 1.0) * glint;

    return half4(half3(clamp(rgb, 0.0, 1.0)), 1.0);
}
"""

#version 330

// Mixes this frame of the world with the blend kept from the frames before it.

uniform sampler2D InSampler;    // this frame
uniform sampler2D PrevSampler;  // the last blended frame

layout(std140) uniform BlendConfig {
    float Amount;
};

in vec2 texCoord;

out vec4 fragColor;

void main() {
    vec4 now = texture(InSampler, texCoord);
    vec4 before = texture(PrevSampler, texCoord);
    // The kept frame starts out clear, so the very first frame is not mixed with black.
    fragColor = vec4(mix(now.rgb, before.rgb, Amount * before.a), 1.0);
}

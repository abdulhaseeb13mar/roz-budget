/** Shared look of the brand's liquid: lime gel under studio softboxes. All colours are linear. */
export const LIQUID_LIGHTING = `
const vec3 LIME = vec3(.485, .896, .066);
const vec3 DEEP = vec3(.030, .098, .010);

float rectLight(vec3 r, vec3 c, vec3 u, vec3 v, float hu, float hv, float soft) {
  vec3 n = normalize(cross(u, v));
  float dn = dot(r, n);
  float t = dot(c, n) / dn;
  if (t < 0. || abs(dn) < 1e-4) return 0.;
  vec3 p = r * t - c;
  float a = abs(dot(p, u)) / hu, b = abs(dot(p, v)) / hv;
  return (1. - smoothstep(1. - soft, 1. + soft, a)) * (1. - smoothstep(1. - soft, 1. + soft, b));
}

/** What the liquid reflects: a dark room, a big overhead softbox, a tall strip and a lime floor glow. */
vec3 studio(vec3 r) {
  vec3 c = mix(vec3(.012, .040, .004), vec3(.050, .075, .050), smoothstep(-.4, 1., r.y));
  c += vec3(1., 1., .97) * 17. * rectLight(r, vec3(-1.0, 2.5, 2.0), vec3(.93, .37, 0.), vec3(0., -.63, .78), 1.75, .62, .07);
  c += vec3(.92, 1., .90) * 9. * rectLight(r, vec3(3.0, .4, .9), vec3(-.29, 0., .96), vec3(0., 1., 0.), .26, 1.7, .14);
  c += vec3(.55, 1., .14) * 2.6 * rectLight(r, vec3(.3, -3.0, 1.2), vec3(1., 0., 0.), vec3(0., .37, .93), 2.6, .5, .5);
  return c;
}

/** Backlight that draws a crisp edge, strongest low on the right and at the top left. */
vec3 rim(vec3 n, float ndv) {
  float e = pow(1. - ndv, 5.);
  float a = smoothstep(-.1, 1., dot(n, normalize(vec3(.80, -.60, 0.))));
  float b = smoothstep(.1, 1., dot(n, normalize(vec3(-.70, .70, 0.))));
  return vec3(.70, 1., .28) * e * (.10 + .95 * a + .45 * b);
}

/** Translucent gel: light enters at the top left and gathers at the bottom right, as in a real drop. */
vec3 gel(vec3 n, vec3 v, float ao, vec3 tint, vec3 deep) {
  float ndv = clamp(dot(n, v), 0., 1.);
  float key = clamp((dot(n, normalize(vec3(-.46, .74, .50))) + .22) / 1.22, 0., 1.);
  float gather = pow(clamp(dot(n, normalize(vec3(.46, -.70, .55))), 0., 1.), 2.6);
  vec3 col = mix(deep, tint * 1.12, smoothstep(.0, .80, key));
  col += mix(tint, vec3(.80, 1., .20), .55) * gather * .55;
  // Thick edges swallow light, then the very rim lights up again.
  col *= mix(.30, 1., smoothstep(.04, .60, ndv));
  col += vec3(.62, 1., .14) * pow(1. - ndv, 3.6) * .50 * (.15 + .85 * gather + .5 * key);
  col *= mix(.22, 1., ao);
  float fres = .055 + .945 * pow(1. - ndv, 5.);
  col = col * (1. - fres) + studio(reflect(-v, n)) * fres * mix(.30, 1., ao);
  return col + rim(n, ndv) * mix(.25, 1., ao);
}

vec3 tone(vec3 c) {
  // Gentle shoulder: keeps the brand lime where it is and rolls the highlights off to white.
  c = max(c, 0.);
  vec3 x = c / (1. + max(vec3(0.), c - .82));
  return pow(clamp(x, 0., 1.), vec3(1. / 2.2));
}
`;

export const SDF_LIB = `
float smin(float a, float b, float k) {
  float h = max(k - abs(a - b), 0.) / k;
  return min(a, b) - h * h * k * .25;
}
/** A vertical round cone: radius r1 at the bottom (p's origin), r2 at height h. */
float roundCone(vec3 p, float r1, float r2, float h) {
  float b = (r1 - r2) / h;
  float a = sqrt(max(1e-5, 1. - b * b));
  vec2 q = vec2(length(p.xz), p.y);
  float k = dot(q, vec2(-b, a));
  if (k < 0.) return length(q) - r1;
  if (k > a * h) return length(q - vec2(0., h)) - r2;
  return dot(q, vec2(a, b)) - r1;
}
float hash(float n) { return fract(sin(n) * 43758.5453); }
float noise1(float x) { float i = floor(x), f = fract(x); f = f * f * (3. - 2. * f); return mix(hash(i), hash(i + 1.), f); }
`;

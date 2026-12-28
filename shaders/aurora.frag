#include <flutter/runtime_effect.glsl>
uniform vec2 uSize;
uniform float uTime;
uniform float uDark;
out vec4 fragColor;
float blob(vec2 p,vec2 c,float r,float s){return 1.0-smoothstep(r-s,r+s,length(p-c));}
void main(){
 vec2 uv=FlutterFragCoord().xy/uSize;float t=uTime;
 vec3 base=mix(vec3(.965,.945,.985),vec3(.035,.030,.065),uDark);
 vec3 a=mix(vec3(.64,.43,.98),vec3(.34,.20,.62),uDark);
 vec3 b=mix(vec3(.38,.78,.78),vec3(.10,.34,.42),uDark);
 vec3 c=mix(vec3(.96,.55,.72),vec3(.38,.17,.39),uDark);
 float x=blob(uv,vec2(.18+.10*sin(t*.7),.20+.12*cos(t*.55)),.62,.42);
 float y=blob(uv,vec2(.82+.10*cos(t*.45),.48+.16*sin(t*.6)),.56,.40);
 float z=blob(uv,vec2(.35+.12*sin(t*.4+2.),.90+.08*cos(t*.8)),.55,.38);
 vec3 color=mix(base,a,x*(uDark>.5?.40:.34));
 color=mix(color,b,y*(uDark>.5?.34:.38));
 color=mix(color,c,z*(uDark>.5?.28:.30));
 float glow=pow(max(0.,1.-abs(uv.y-(.46+.12*sin(uv.x*5.+t)))),5.);
 color+=vec3(.16,.12,.22)*glow*(.12+.10*sin(t));
 fragColor=vec4(color,1.);
}
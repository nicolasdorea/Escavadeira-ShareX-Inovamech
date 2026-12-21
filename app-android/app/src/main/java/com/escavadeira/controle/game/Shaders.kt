package com.escavadeira.controle.game

internal const val DEPTH_VS = """
layout(location=0) in vec3 p; uniform mat4 m; uniform float k;
void main(){ gl_Position = m * vec4(p*k,1.); }"""
internal const val DEPTH_FS = "precision mediump float; void main(){}"

internal const val MAIN_VS = """
layout(location=0) in vec3 p; layout(location=1) in vec3 n; layout(location=2) in float e;
uniform mat4 model, vp, sun; uniform float k;
out vec3 w, nn; out vec4 sc; out float ex; out vec3 loc;
void main(){ vec4 a = model*vec4(p*k,1.); w=a.xyz; nn=mat3(model)*n; sc=sun*vec4(a.xyz+normalize(nn)*1.6,1.); ex=e; loc=p*k; gl_Position=vp*a; }"""

// kind: 0 peca da maquina, 1 terreno, 2 chao distante, 3 terra solta, 4 cone listrado
internal const val MAIN_FS = """
precision highp float; precision highp sampler2DShadow;
in vec3 w, nn; in vec4 sc; in float ex; in vec3 loc; out vec4 o;
uniform vec3 color, eye, sunDir; uniform int kind; uniform float gloss; uniform sampler2DShadow sm;
float h2(vec2 p){ p=fract(p*vec2(123.34,456.21)); p+=dot(p,p+45.32); return fract(p.x*p.y); }
float ns(vec2 p){ vec2 i=floor(p), f=fract(p); f=f*f*(3.-2.*f); return mix(mix(h2(i),h2(i+vec2(1,0)),f.x),mix(h2(i+vec2(0,1)),h2(i+vec2(1,1)),f.x),f.y); }
float shade(){ vec3 q=sc.xyz*.5+.5; if(q.x<0.||q.x>1.||q.y<0.||q.y>1.||q.z>1.) return 1.; float s=0.; for(int i=-1;i<=1;i++) for(int j=-1;j<=1;j++) s+=texture(sm,vec3(q.xy+vec2(i,j)*(1.1/1536.),q.z-.0012)); return s/9.; }
void main(){
  vec3 N=normalize(nn), V=normalize(eye-w), L=sunDir, c=color; float g=gloss;
  if(kind==1||kind==2||kind==3){
    float a=ns(w.xy*.012), b=ns(w.xy*.09), d=ns(w.xy*.42+w.z*.3);
    vec3 dry=mix(vec3(.60,.47,.32),vec3(.70,.57,.40),a), wet=mix(vec3(.31,.21,.13),vec3(.40,.28,.18),b);
    vec3 grass=mix(vec3(.33,.40,.19),vec3(.45,.48,.25),b);
    float dug=kind==3?1.:smoothstep(1.5,9.,abs(ex));
    c=mix(dry,wet,dug); if(kind!=3){ float far=smoothstep(700.,1150.,max(abs(w.x),abs(w.y))+a*220.-110.); c=mix(c,grass,far*(1.-dug)); }
    c*=.80+.28*d+.10*b; N=normalize(N+vec3(ns(w.xy*.5)-.5,ns(w.yx*.5+7.)-.5,0.)*.45); g=.03;
  }
  if(kind==4){ c=mix(color,vec3(.95),step(.5,fract(loc.z/22.+.15))*step(14.,loc.z)); }
  float nl=max(dot(N,L),0.), s=shade();
  vec3 amb=mix(vec3(.30,.25,.20),vec3(.50,.60,.74),N.z*.5+.5);
  vec3 H=normalize(L+V); float sp=pow(max(dot(N,H),0.),48.)*g*s; float fr=pow(1.-max(dot(N,V),0.),4.)*g*.6;
  vec3 r=c*(amb*.62+vec3(1.18,1.06,.88)*nl*s)+vec3(1.,.95,.85)*sp*1.4+vec3(.55,.68,.85)*fr;
  float fog=1.-exp(-pow(length(w-eye)/3600.,2.)); r=mix(r,vec3(.74,.82,.90),fog);
  r=r/(r+.72)*1.52; o=vec4(pow(max(r,0.),vec3(.95)),1.);
}"""

internal const val SKY_VS = """
out vec2 q; void main(){ q=vec2(float((gl_VertexID<<1)&2),float(gl_VertexID&2))*2.-1.; gl_Position=vec4(q,.9999,1.); }"""
internal const val SKY_FS = """
precision highp float; in vec2 q; out vec4 o; uniform vec3 f, r, u, sunDir; uniform float tx, ty;
void main(){ vec3 d=normalize(f+r*q.x*tx+u*q.y*ty); float t=clamp(d.z*1.6,0.,1.); vec3 c=mix(vec3(.80,.87,.93),vec3(.28,.52,.82),sqrt(t)); float s=max(dot(d,sunDir),0.); c+=vec3(1.,.85,.55)*(pow(s,500.)*1.4+pow(s,12.)*.18); o=vec4(c,1.); }"""

internal const val DUST_VS = """
layout(location=0) in vec3 p; uniform mat4 vp; uniform float px; out float a; void main(){ gl_Position=vp*vec4(p,1.); gl_PointSize=clamp(px*5.5/gl_Position.w,2.,26.); a=fract(p.x*1.7+p.y*.9); }"""
internal const val DUST_FS = """
precision mediump float; in float a; out vec4 o; void main(){ vec2 d=gl_PointCoord-.5; if(dot(d,d)>.25) discard; o=vec4(mix(vec3(.30,.20,.12),vec3(.46,.33,.21),a)*(1.1-.5*length(d)),1.); }"""

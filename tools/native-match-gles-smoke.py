"""Real GLES 3 shader and depth/weapon pass smoke on Mesa surfaceless EGL."""
import os, ctypes as C, pathlib, json, re
os.environ.setdefault("EGL_PLATFORM","surfaceless")
os.environ.setdefault("LIBGL_ALWAYS_SOFTWARE","1")
egl=C.CDLL("libEGL.so.1"); gl=C.CDLL("libGLESv2.so.2")
I=C.c_int; U=C.c_uint; F=C.c_float; P=C.c_void_p
def bind(lib,n,res,*args):
 f=getattr(lib,n);f.restype=res;f.argtypes=args;return f
get=bind(egl,"eglGetDisplay",P,P);init=bind(egl,"eglInitialize",U,P,C.POINTER(I),C.POINTER(I))
choose=bind(egl,"eglChooseConfig",U,P,C.POINTER(I),C.POINTER(P),I,C.POINTER(I))
surface=bind(egl,"eglCreatePbufferSurface",P,P,P,C.POINTER(I))
context=bind(egl,"eglCreateContext",P,P,P,P,C.POINTER(I))
current=bind(egl,"eglMakeCurrent",U,P,P,P,P)
assert bind(egl,"eglBindAPI",U,U)(0x30A0)
d=get(None);a,b=I(),I();assert init(d,C.byref(a),C.byref(b))
attrs=(I*13)(0x3033,1,0x3040,0x40,0x3024,8,0x3023,8,0x3022,8,0x3025,24,0x3038)
cfg=P();n=I();assert choose(d,attrs,C.byref(cfg),1,C.byref(n)) and n.value
surf=surface(d,cfg,(I*5)(0x3057,64,0x3056,64,0x3038))
ctx=context(d,cfg,None,(I*3)(0x3098,3,0x3038));assert surf and ctx and current(d,surf,surf,ctx)
root=pathlib.Path("app/src/main/assets/native")
page=pathlib.Path("app/src/main/assets/offline/index.html").read_text()
def shader(kind,name,variable):
 src=(root/name).read_text().strip();assert src==re.search("const "+variable+"='([^'\n]*)';",page)[1]
 b=src.encode();sid=bind(gl,"glCreateShader",U,U)(kind);arr=(C.c_char_p*1)(b)
 bind(gl,"glShaderSource",None,U,I,C.POINTER(C.c_char_p),C.POINTER(I))(sid,1,arr,None)
 bind(gl,"glCompileShader",None,U)(sid);ok=I();bind(gl,"glGetShaderiv",None,U,U,C.POINTER(I))(sid,0x8B81,C.byref(ok))
 if not ok.value:
  msg=C.create_string_buffer(8192);bind(gl,"glGetShaderInfoLog",None,U,I,C.POINTER(I),P)(sid,len(msg),None,msg);raise RuntimeError(msg.value)
 return sid
v=shader(0x8B31,"match.vert","VS3");f=shader(0x8B30,"match.frag","FS3");program=bind(gl,"glCreateProgram",U)()
attach=bind(gl,"glAttachShader",None,U,U);attach(program,v);attach(program,f);bind(gl,"glLinkProgram",None,U)(program)
ok=I();bind(gl,"glGetProgramiv",None,U,U,C.POINTER(I))(program,0x8B82,C.byref(ok));assert ok.value
bind(gl,"glUseProgram",None,U)(program)
uniform=bind(gl,"glGetUniformLocation",I,U,C.c_char_p)
def vec(name,v):
 loc=uniform(program,name.encode());bind(gl,"glUniform"+str(len(v))+"f",None,I,*[F]*len(v))(loc,*v)
for name,v in {"uEye":[0,0,0],"uRight":[1,0,0],"uForward":[0,1,0],"uUp":[0,0,1],"uFocal":[1,1],"uSun":[0,0,1],"uTint":[1,1,1],"uFog":[0,0,0],"uOffset":[0,0,0],"uScene":[1],"uTime":[0],"uAmbient":[.5]}.items():vec(name,v)
bind(gl,"glUniformMatrix3fv",None,I,I,U,C.POINTER(F))(uniform(program,b"uModel"),1,0,(F*9)(1,0,0,0,1,0,0,0,1))
bind(gl,"glViewport",None,I,I,I,I)(0,0,64,64)
bind(gl,"glEnable",None,U)(0x0B71);bind(gl,"glDepthFunc",None,U)(0x0203)
bind(gl,"glClearColor",None,F,F,F,F)(.65,.73,.78,1)
clear=bind(gl,"glClear",None,U);clear(0x4000|0x0100)
buffer=U();bind(gl,"glGenBuffers",None,I,C.POINTER(U))(1,C.byref(buffer));bind(gl,"glBindBuffer",None,U,U)(0x8892,buffer)
attrib=bind(gl,"glGetAttribLocation",I,U,C.c_char_p);enable=bind(gl,"glEnableVertexAttribArray",None,U);pointer=bind(gl,"glVertexAttribPointer",None,U,I,U,U,I,P)
for i,(name,count) in enumerate([(b"aPos",3),(b"aNormal",3),(b"aColor",3),(b"aMat",1)]):
 loc=attrib(program,name);assert loc>=0;enable(loc);pointer(loc,count,0x1406,0,40,P(12*i))
def draw(color,y):
 data=[]
 for x,z in [(-1,-1),(1,-1),(0,1)]:data.extend([x,y,z,0,-1,0,*color,10])
 arr=(F*30)(*data);bind(gl,"glBufferData",None,U,C.c_ssize_t,P,U)(0x8892,C.sizeof(arr),arr,0x88E4)
 bind(gl,"glDrawArrays",None,U,I,I)(4,0,3)
def pixel():
 p=(C.c_ubyte*4)();bind(gl,"glReadPixels",None,I,I,I,I,U,U,P)(32,32,1,1,0x1908,0x1401,p);return list(p)
draw([1,0,0],2);p=pixel();assert p[0]>200 and p[1]<40,p
# Farther gun is deliberately occluded until the renderer clears depth for the viewmodel.
draw([0,1,0],3);p=pixel();assert p[0]>200 and p[1]<40,p
clear(0x0100);vec("uScene",[0]);draw([0,1,0],3);p=pixel();assert p[1]>200 and p[0]<40,p
assert bind(gl,"glGetError",U)()==0
print("PASS real GLES 3 shader compilation, camera projection, depth and viewmodel pass",pixel())

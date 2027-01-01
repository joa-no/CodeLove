-- Copyright (c) 2026 joa-no (original CodeLove contributions)
-- SPDX-License-Identifier: GPL-3.0-only
local menori = require "menori"
local json = require "libs.json"
local g = love.graphics
local vec3, quat = menori.ml.vec3, menori.ml.quat
local root, scene = menori.Node(), menori.Scene()
local nodes, templates, textures = {}, {}, {}
local canvas, camera, environment, state, last, grid
local source = love.filesystem.getSource()
local elapsed = 1
local vx,vy,vw,vh = 0,0,1,1

local lit = [[
varying vec3 normal;
uniform vec4 baseColor;
vec4 effect(vec4 color, Image tex, vec2 uv, vec2 screen) {
    vec4 c = Texel(tex, uv) * baseColor;
    vec3 n = normalize(normal);
    float light = 0.34 + 0.66 * max(0.0, dot(n, normalize(vec3(-0.45,0.85,0.65))));
    if (c.a < 0.05) discard;
    return vec4(c.rgb * light, c.a);
}
]]
local gridCode = [[
uniform vec4 baseColor;
varying vec4 frag_position;
vec4 effect(vec4 color, Image tex, vec2 uv, vec2 screen) {
    vec2 p = uv * 40.0;
    vec2 f = abs(fract(p - 0.5) - 0.5) / max(fwidth(p), vec2(0.0001));
    float line = 1.0 - min(min(f.x,f.y),1.0);
    float fade = 1.0 - smoothstep(12.0,35.0,length(frag_position.xyz));
    float contrast = baseColor.r > 0.5 ? -0.16 : 0.10;
    return vec4(baseColor.rgb + vec3(contrast * line * fade),1.0);
}
]]
local function read(path)
    local f=io.open(source.."/"..path,"rb")
    if not f then return nil end
    local data=f:read("*a");f:close();return data
end
local function mesh(shape)
    if not templates[shape] then
        local hierarchy=menori.NodeTreeBuilder.create(menori.glTFLoader.load("meshes/"..shape..".glb"))[1]
        hierarchy:traverse(function(n) if n.mesh then templates[shape]=n.mesh end end)
        assert(templates[shape],"Missing primitive "..shape)
    end
    return templates[shape]
end
local function texture(path)
    if path=="" then return nil end
    if not path:match("^textures/[0-9a-f]+%.png$") then return nil end
    if not textures[path] then
        local data=read(path)
        if not data then return nil end
        local file=love.filesystem.newFileData(data,path)
        local pixels=love.image.newImageData(file)
        textures[path]=love._version_major>11 and g.newTexture(pixels) or g.newImage(pixels)
        pixels:release()
    end
    return textures[path]
end
local function model(shape, shader)
    local material=menori.Material({shader_fragcode=shader or lit})
    material:set("baseColor",{1,1,1,1})
    if shape=="PLANE" then material.mesh_cull_mode="none" end
    return menori.ModelNode(mesh(shape),material)
end
local outline
local function layout()
    outline=nil
    local w,h=g.getDimensions()
    local v=state and state.view or {0,0,1,1}
    vx,vy=math.floor(v[1]*w+.5),math.floor(v[2]*h+.5)
    vw,vh=math.max(1,math.floor(v[3]*w+.5)),math.max(1,math.floor(v[4]*h+.5))
    local ratio=math.min(1,1600/math.max(vw,vh))
    local cw,ch=math.max(1,math.floor(vw*ratio)),math.max(1,math.floor(vh*ratio))
    if not canvas or canvas:getWidth()~=cw or canvas:getHeight()~=ch then
        if canvas then canvas:release() end
        canvas=g.newCanvas(cw,ch)
        camera=menori.PerspectiveCamera(48,cw/ch,.1,1000)
        environment=menori.Environment(camera)
    end
    local c=state and state.camera or {.65,.38,6,0,.5,0}
    local horizontal=c[3]*math.cos(c[2])
    camera.center=vec3(c[4],c[5],c[6])
    camera.eye=vec3(c[4]+horizontal*math.sin(c[1]),c[5]+c[3]*math.sin(c[2]),c[6]+horizontal*math.cos(c[1]))
    camera:update_view_matrix()
end
local function apply(s)
    state=s
    local seen,usedTextures={},{}
    for _,item in ipairs(s.objects) do
        local n=nodes[item.id]
        if not n then n=model(item.shape);n.editorShape=item.shape;nodes[item.id]=n;root:attach(n) end
        seen[item.id]=true;usedTextures[item.texture]=true
        n:set_position(vec3(unpack(item.p)))
        n:set_rotation(quat(unpack(item.q)))
        n:set_scale(vec3(unpack(item.s)))
        n.render_flag=item.visible
        if n.texturePath~=item.texture then
            n.material.main_texture=texture(item.texture)
            n.texturePath=item.texture
        end
        n.material:set("baseColor",item.color)
    end
    for id,n in pairs(nodes) do if not seen[id] then root:detach(n);nodes[id]=nil end end
    for path,image in pairs(textures) do if not usedTextures[path] then textures[path]=nil;image:release() end end
    grid.material:set("baseColor",s.background)
    layout()
end
local function updateState()
    local raw=read("state.json")
    if raw and raw~=last then
        local ok,s=pcall(json.decode,raw)
        if ok and type(s)=="table" then apply(s);last=raw end
    end
end
function love.load()
    grid=model("PLANE",gridCode)
    grid:set_scale(40,1,40);grid:set_position(0,-.005,0)
    -- A background guide must never write depth over scene geometry.
    grid.layer=-1
    grid.material.depth_test=false
    root:attach(grid)
    grid.material:set("baseColor",{.11,.12,.16,1})
    layout();updateState()
end
function love.resize() layout() end
function love.update(dt)
    elapsed=elapsed+dt
    if elapsed>=1/60 then elapsed=0;updateState() end
    scene:update_nodes(root,environment)
end
local function project(x,y,z)
    local w,h=canvas:getDimensions()
    local p=camera:world_to_screen_point(x,y,z,{0,0,w,h})
    return vx+p.x*vw/w,vy+p.y*vh/h
end
local edges={{1,2},{1,3},{1,5},{2,4},{2,6},{3,4},{3,7},{4,8},{5,6},{5,7},{6,8},{7,8}}
local axisColors={{1,.38,.43},{.39,.85,.49},{.42,.61,1}}
local function handles(n)
    local h=state.handles
    if not h then return end
    local pivot=n.world_matrix:multiply_vec3(vec3(0,0,0))
    local ox,oy=project(pivot.x,pivot.y,pivot.z)
    local scale=vh/h[1]
    local dp,active=h[2]*scale,h[3]
    local function drawAxis(axis)
        local path=h[axis+3]
        if #path<4 then return end
        local color=axisColors[axis]
        g.setColor(color[1],color[2],color[3],(active==0 or active==axis) and 1 or .57)
        g.setLineWidth(math.max(1,(active==axis and 3.5 or 2.5)*dp))
        local function point(i)
            return ox+path[i]*scale*.1,oy+path[i+1]*scale*.1
        end
        local px,py
        for i=1,#path,2 do
            if path[i] then
                local x,y=point(i)
                if px and (x~=px or y~=py) then g.line(px,py,x,y) end
                px,py=x,y
            else px,py=nil,nil end
        end
        if state.tool==2 or not px then return end
        local dx,dy=px-ox,py-oy
        local len=math.sqrt(dx*dx+dy*dy)
        if len<.001 then return end
        dx,dy=dx/len,dy/len
        if state.tool==1 then
            local l,w=12*dp,5*dp
            g.polygon("fill",px,py,px-l*dx-w*dy,py-l*dy+w*dx,px-l*dx+w*dy,py-l*dy-w*dx)
        else
            local r=4.5*dp
            g.rectangle("fill",px-r,py-r,2*r,2*r)
        end
        local font=g.getFont()
        local label=string.sub("XYZ",axis,axis)
        local size=11*dp/font:getHeight()
        g.print(label,px+dx*10*dp-font:getWidth(label)*size*.5,py+dy*10*dp-5.5*dp,0,size,size)
    end
    for axis=1,3 do if active~=axis then drawAxis(axis) end end
    if active>0 then drawAxis(active) end
end
-- All current primitives are convex. Their projected hull traces the visible
-- silhouette, including perspective and non-uniform scale.
local vertices={}
local function silhouette(n)
    local mesh=n.mesh
    local localPoints=vertices[mesh]
    if not localPoints then
        localPoints={}
        for i=1,mesh.lg_mesh:getVertexCount() do
            local x,y,z=mesh.lg_mesh:getVertexAttribute(i,mesh.vertex_attribute_index)
            localPoints[i]=vec3(x,y,z)
        end
        vertices[mesh]=localPoints
    end
    local points={}
    local eye=camera.eye
    local forward=camera.center-eye
    for _,v in ipairs(localPoints) do
        local p=n.world_matrix:multiply_vec3(v)
        local depth=(p.x-eye.x)*forward.x+(p.y-eye.y)*forward.y+(p.z-eye.z)*forward.z
        if depth<=0 then return {} end
        local x,y=project(p.x,p.y,p.z)
        points[#points+1]={x,y}
    end
    table.sort(points,function(a,b) return a[1]<b[1] or (a[1]==b[1] and a[2]<b[2]) end)
    local hull={}
    local function append(p,base)
        while #hull>=base+2 do
            local a,b=hull[#hull-1],hull[#hull]
            if (b[1]-a[1])*(p[2]-a[2])>(b[2]-a[2])*(p[1]-a[1]) then break end
            hull[#hull]=nil
        end
        hull[#hull+1]=p
    end
    for i=1,#points do append(points[i],0) end
    local base=#hull-1
    for i=#points-1,1,-1 do append(points[i],base) end
    local line={}
    for _,p in ipairs(hull) do
        if line[#line-1]~=p[1] or line[#line]~=p[2] then
            line[#line+1]=p[1];line[#line+1]=p[2]
        end
    end
    return line
end
local function selected()
    local n=state and nodes[state.selected]
    if not n or not n.render_flag then return end
    g.setColor(unpack(state.accent));g.setLineWidth(1.6)
    if n.editorShape~="BOX" then
        outline=outline or silhouette(n)
        if #outline>=4 then g.line(outline) end
        handles(n)
        return
    end
    -- Transform the local corners once, preserving the mesh orientation.
    local b=n.mesh.bound
    local points={}
    for _,z in ipairs({b.min.z,b.max.z}) do
        for _,y in ipairs({b.min.y,b.max.y}) do
            for _,x in ipairs({b.min.x,b.max.x}) do
                local p=n.world_matrix:multiply_vec3(vec3(x,y,z))
                local a,c=project(p.x,p.y,p.z);points[#points+1]={a,c}
            end
        end
    end
    for _,e in ipairs(edges) do
        local a,b=points[e[1]],points[e[2]]
        if a[1]~=b[1] or a[2]~=b[2] then g.line(a[1],a[2],b[1],b[2]) end
    end
    handles(n)

end
local function viewAxes()
    if not state then return end
    local c=state.camera
    local ox,oy=project(c[4],c[5],c[6])
    local bx,by=vx+vw-36,vy+35
    for _,a in ipairs({{1,0,0,1,.24,.29,"X"},{0,1,0,.33,.95,.32,"Y"},{0,0,1,.3,.53,1,"Z"}}) do
        local ex,ey=project(c[4]+a[1],c[5]+a[2],c[6]+a[3])
        local dx,dy=ex-ox,ey-oy
        local len=math.sqrt(dx*dx+dy*dy)
        if len>0.01 then
            local x,y=bx+dx/len*22,by+dy/len*22
            g.setColor(a[4],a[5],a[6],1);g.setLineWidth(2);g.line(bx,by,x,y)
            g.print(a[7],x+2,y-5)
        end
    end
end
function love.draw()
    local bg=state and state.background or {.08,.09,.12,1}
    g.setCanvas({canvas,depth=true});g.clear(bg[1],bg[2],bg[3],1,0,1)
    g.setColor(1,1,1,1);scene:render_nodes(root,environment)
    g.setCanvas();g.setDepthMode();g.setShader()
    g.clear(bg[1],bg[2],bg[3],1);g.setColor(1,1,1,1)
    g.draw(canvas,vx,vy,0,vw/canvas:getWidth(),vh/canvas:getHeight())
    g.setScissor(vx,vy,vw,vh);selected();viewAxes();g.setScissor()
end

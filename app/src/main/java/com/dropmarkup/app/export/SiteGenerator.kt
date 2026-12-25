package com.dropmarkup.app.export

import com.dropmarkup.app.data.ElementModel
import com.dropmarkup.app.data.ElementType
import com.dropmarkup.app.data.ProjectDocument
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Builds a self-contained static website. Exported archives contain website files only. */
object SiteGenerator {
    data class Result(val zipFile: File, val siteFolder: File)

    fun build(project: ProjectDocument, outputRoot: File): Result {
        require(project.name.isNotBlank()) { "Give your website a name first." }
        if (project.mobileElements.isEmpty() && project.desktopElements.isEmpty()) {
            throw IllegalStateException("Add at least one element before building your website.")
        }
        if (!outputRoot.exists() && !outputRoot.mkdirs()) throw IllegalStateException("Cannot create export folder.")

        val safeName = project.name.replace(Regex("[^A-Za-z0-9_-]"), "_").trim('_').ifBlank { "DropMarkup_Site" }.take(48)
        val stamp = System.currentTimeMillis()
        val folder = File(outputRoot, "${safeName}_$stamp")
        val assets = File(folder, "assets").apply { mkdirs() }
        val cssDir = File(folder, "css").apply { mkdirs() }
        val jsDir = File(folder, "js").apply { mkdirs() }
        if (!folder.mkdirs() && !folder.isDirectory) throw IllegalStateException("Cannot create website workspace.")

        val all = (project.mobileElements + project.desktopElements).distinctBy { it.id }
        val sourceAssets = buildList {
            all.forEach { element ->
                if (element.type == ElementType.IMAGE && element.assetPath.isNotBlank()) add(element.assetPath)
                if (element.type == ElementType.CAROUSEL) addAll(element.carouselItems)
                if (element.fontAssetPath.isNotBlank()) add(element.fontAssetPath)
            }
        }.distinct()
        val assetNames = linkedMapOf<String, String>()
        sourceAssets.forEachIndexed { index, path ->
            val src = File(path)
            if (src.exists() && src.isFile) {
                val ext = src.extension.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) } ?: "bin"
                val base = src.nameWithoutExtension.replace(Regex("[^A-Za-z0-9_-]"), "_").take(32).ifBlank { "asset" }
                val targetName = "${base}_${index + 1}.$ext"
                src.copyTo(File(assets, targetName), overwrite = true)
                assetNames[path] = "assets/$targetName"
            }
        }

        val mobile = renderElements(project.mobileElements, "mobile", assetNames)
        val desktop = renderElements(project.desktopElements, "desktop", assetNames)
        File(folder, "index.html").writeText(html(project, mobile, desktop), Charsets.UTF_8)
        File(cssDir, "style.css").writeText(css(project, all, assetNames), Charsets.UTF_8)
        File(jsDir, "main.js").writeText(js(), Charsets.UTF_8)
        File(folder, "README.txt").writeText(
            "${project.name}\n\nOpen index.html in a modern browser.\nThis self-contained website was exported with DropMarkup.\nNo build step or external runtime library is required.\n",
            Charsets.UTF_8
        )

        val zip = File(outputRoot, "${safeName}_$stamp.zip")
        try {
            ZipOutputStream(FileOutputStream(zip)).use { out ->
                folder.walkTopDown().filter { it.isFile }.forEach { file ->
                    val relative = file.relativeTo(folder).invariantSeparatorsPath
                    out.putNextEntry(ZipEntry(relative))
                    file.inputStream().use { input -> input.copyTo(out) }
                    out.closeEntry()
                }
            }
        } catch (error: Exception) {
            zip.delete()
            throw error
        }
        if (!zip.exists() || zip.length() == 0L) throw IllegalStateException("Website ZIP could not be created.")
        return Result(zip, folder)
    }

    private fun renderElements(elements: List<ElementModel>, device: String, assetNames: Map<String, String>): String = buildString {
        elements.forEach { e ->
            val visible = if (device == "mobile") e.visibleMobile else e.visibleDesktop
            if (!visible) return@forEach
            val id = "el_${e.id.replace("-", "")}" 
            val style = "left:${e.x.coerceIn(0f, 1f) * 100}%;top:${e.y.coerceIn(0f, 1f) * 100}%;width:${e.width.coerceIn(.02f, 1f) * 100}%;height:${e.height.coerceIn(.02f, 1f) * 100}%;--dm-color:${esc(e.color)};--dm-fill:${esc(e.fill)};--dm-radius:${e.radius.coerceIn(0f, 100f)}px;--dm-duration:${e.durationMs.coerceIn(100, 10000)}ms;opacity:${e.opacity.coerceIn(0f, 1f)};transform:rotate(${e.rotation}deg);"
            val animation = e.animation.takeIf { it.isNotBlank() } ?: "none"
            val animationAttr = "data-animation=\"${esc(animation)}\""
            when (e.type) {
                ElementType.TEXT -> {
                    val text = renderText(e)
                    val font = assetNames[e.fontAssetPath]
                    val family = if (font != null) "'dm-font-${e.fontAssetPath.hashCode()}'" else "'${esc(e.fontFamily.ifBlank { "sans-serif" })}'"
                    append("<div id=\"$id\" class=\"dm-element dm-text dm-animate\" $animationAttr style=\"$style font-size:${e.fontSize.coerceIn(8f, 160f)}px;font-family:$family;\">$text</div>\n")
                }
                ElementType.SHAPE -> append("<div id=\"$id\" class=\"dm-element dm-shape dm-animate\" $animationAttr style=\"$style\"></div>\n")
                ElementType.BUTTON -> append("<button type=\"button\" id=\"$id\" class=\"dm-element dm-button dm-animate\" $animationAttr data-action=\"${esc(e.actionType)}\" data-value=\"${esc(e.actionValue)}\" style=\"$style\">${esc(e.text)}</button>\n")
                ElementType.IMAGE -> {
                    val src = assetNames[e.assetPath]
                    if (src != null) append("<img id=\"$id\" class=\"dm-element dm-image dm-animate\" $animationAttr src=\"${esc(src)}\" alt=\"${esc(e.text)}\" style=\"$style\" loading=\"lazy\"/>\n")
                    else append("<div id=\"$id\" class=\"dm-element dm-image-placeholder\" style=\"$style\">Add image</div>\n")
                }
                ElementType.CAROUSEL -> {
                    val slides = if (e.carouselItems.isEmpty()) {
                        "<div class=\"dm-slide active\"><div class=\"dm-slide-label\">${esc(e.text.ifBlank { "Add carousel images" })}</div></div>"
                    } else e.carouselItems.mapIndexedNotNull { i, path ->
                        val src = assetNames[path] ?: return@mapIndexedNotNull null
                        "<div class=\"dm-slide ${if (i == 0) "active" else ""}\"><img src=\"${esc(src)}\" alt=\"Slide ${i + 1}\" loading=\"lazy\"></div>"
                    }.joinToString("")
                    append("<div id=\"$id\" class=\"dm-element dm-carousel dm-animate\" data-carousel-style=\"${esc(e.carouselStyle)}\" $animationAttr style=\"$style\">$slides<button class=\"dm-prev\" type=\"button\" aria-label=\"Previous slide\">‹</button><button class=\"dm-next\" type=\"button\" aria-label=\"Next slide\">›</button></div>\n")
                }
            }
        }
    }

    private fun renderText(e: ElementModel): String {
        val source = e.text
        val target = e.gradientTargetText
        val colors = e.textGradientColors.take(4)
        if (colors.size < 2) return esc(source).replace("\n", "<br>")
        val gradientStyle = "background:linear-gradient(90deg,${colors.joinToString(",") { esc(it) }});-webkit-background-clip:text;background-clip:text;color:transparent;${if (e.animatedGradient) "background-size:220% 220%;animation:dm-gradient 4s ease infinite;" else ""}"
        if (target.isNotBlank() && source.contains(target)) {
            val parts = source.split(target, limit = 2)
            return esc(parts[0]).replace("\n", "<br>") + "<span class=\"dm-gradient-text\" style=\"$gradientStyle\">${esc(target)}</span>" + esc(parts.getOrElse(1) { "" }).replace("\n", "<br>")
        }
        return "<span class=\"dm-gradient-text\" style=\"$gradientStyle\">${esc(source).replace("\n", "<br>")}</span>"
    }

    private fun html(project: ProjectDocument, mobile: String, desktop: String): String {
        val mobileBg = backgroundCss(project)
        return """<!doctype html>
<html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="theme-color" content="#F7F7F4"><meta name="description" content="${esc(project.name)} website"><title>${esc(project.name)}</title><link rel="stylesheet" href="css/style.css"></head>
<body><main class="dm-page" id="dm-page" style="$mobileBg"><section class="dm-canvas dm-mobile" aria-label="Mobile layout">$mobile</section><section class="dm-canvas dm-desktop" aria-label="Desktop layout">$desktop</section></main><div class="dm-popup" id="dm-popup" role="dialog" aria-modal="true" aria-hidden="true"><div class="dm-popup-card"><button class="dm-popup-close" type="button" aria-label="Close">×</button><div id="dm-popup-content"></div></div></div><script src="js/main.js" defer></script></body></html>"""
    }

    private fun backgroundCss(project: ProjectDocument): String = when (project.backgroundMode) {
        "gradient" -> "background:linear-gradient(${project.gradientAngle.coerceIn(0, 360)}deg,${project.gradientColors.take(4).joinToString(",") { esc(it) }});"
        "lighting" -> "background:radial-gradient(circle at ${project.lightX.coerceIn(0f, 1f) * 100}% ${project.lightY.coerceIn(0f, 1f) * 100}%,${esc(project.lightColor)}${(project.lightIntensity.coerceIn(0f, 1f) * 100).toInt().toString(16).padStart(2, '0')},transparent ${(project.lightSize.coerceIn(.1f, 1.5f) * 65).toInt()}%),${esc(project.background)};"
        "rgb" -> "background:linear-gradient(${project.gradientAngle.coerceIn(0, 360)}deg,${project.gradientColors.take(4).joinToString(",") { esc(it) }});background-size:260% 260%;animation:dm-gradient 9s ease infinite,dm-rgb-hue 24s linear infinite;"
        else -> "background:${esc(project.background)};"
    }

    private fun css(project: ProjectDocument, elements: List<ElementModel>, assetNames: Map<String, String>): String {
        val fontFaces = elements.distinctBy { it.fontAssetPath }.mapNotNull { e ->
            val path = assetNames[e.fontAssetPath] ?: return@mapNotNull null
            "@font-face{font-family:'dm-font-${e.fontAssetPath.hashCode()}';src:url('../${esc(path)}') format('${if (path.endsWith(".otf", true)) "opentype" else "truetype"}');font-display:swap}"
        }.joinToString("\n")
        return """
:root{color-scheme:light;--ink:#17191B;--paper:#F7F7F4;--accent:#C45A36;--muted:#777B80;font-family:Inter,ui-sans-serif,system-ui,-apple-system,BlinkMacSystemFont,"Segoe UI",sans-serif}
*{box-sizing:border-box}html,body{margin:0;min-height:100%;background:#F0F0EC;color:var(--ink)}body{overflow-x:hidden}.dm-page{position:relative;margin:0 auto;min-height:100vh;max-width:100%;overflow:hidden}.dm-canvas{position:relative;margin:0 auto;overflow:hidden;min-height:100vh}.dm-mobile{display:block;width:min(100%,430px);min-height:100svh}.dm-desktop{display:none;width:min(100%,1440px);min-height:100vh}
.dm-element{position:absolute;box-sizing:border-box;transform-origin:center center}.dm-text{color:var(--dm-color);line-height:1.2;white-space:normal;overflow-wrap:anywhere}.dm-gradient-text{color:transparent!important;-webkit-background-clip:text;background-clip:text}.dm-shape{background:var(--dm-fill);border-radius:var(--dm-radius)}.dm-button{display:flex;align-items:center;justify-content:center;border:0;border-radius:var(--dm-radius);background:var(--dm-fill);color:var(--dm-color);font:600 15px/1.2 system-ui,sans-serif;cursor:pointer;padding:8px 12px;transition:transform .22s ease,filter .22s ease;touch-action:manipulation}.dm-button:hover{transform:translateY(-2px);filter:brightness(.97)}.dm-button:active{transform:scale(.97)}.dm-image{object-fit:cover;border-radius:var(--dm-radius)}.dm-image-placeholder{display:grid;place-items:center;background:#E9E8E2;color:#777;border-radius:var(--dm-radius)}
.dm-carousel{display:block;background:#E9E8E2;border-radius:var(--dm-radius);overflow:hidden;perspective:900px;touch-action:pan-y}.dm-slide{position:absolute;inset:0;width:100%;height:100%;display:flex;align-items:center;justify-content:center;opacity:0;pointer-events:none;transition:transform .48s cubic-bezier(.2,.7,.2,1),opacity .38s ease;transform-style:preserve-3d;backface-visibility:hidden}.dm-slide.active{opacity:1;pointer-events:auto}.dm-slide img{width:100%;height:100%;object-fit:cover}.dm-slide-label{padding:18px;text-align:center;font-weight:600}.dm-prev,.dm-next{position:absolute;z-index:5;top:50%;transform:translateY(-50%);border:0;border-radius:50%;width:36px;height:36px;background:#FFFFFFE8;color:#17191B;font-size:24px;line-height:1;cursor:pointer;box-shadow:0 2px 12px #0002}.dm-prev{left:8px}.dm-next{right:8px}
.dm-popup{display:none;position:fixed;inset:0;z-index:99;background:#10101066;align-items:center;justify-content:center;padding:20px}.dm-popup.open{display:flex}.dm-popup-card{position:relative;background:white;border-radius:18px;padding:28px;max-width:420px;width:100%;min-height:120px;box-shadow:0 20px 70px #0002}.dm-popup-close{position:absolute;right:12px;top:8px;border:0;background:none;font-size:26px;cursor:pointer}
.dm-animate{opacity:0;animation:dm-fade-up var(--dm-duration,700ms) cubic-bezier(.2,.7,.2,1) forwards}.dm-animate[data-animation="none"]{opacity:1;animation:none}.dm-animate[data-animation="fadeIn"]{animation-name:dm-fade}.dm-animate[data-animation="fadeInDown"]{animation-name:dm-fade-down}.dm-animate[data-animation="fadeInLeft"]{animation-name:dm-fade-left}.dm-animate[data-animation="fadeInRight"]{animation-name:dm-fade-right}.dm-animate[data-animation="blurIn"]{animation-name:dm-blur}.dm-animate[data-animation="typewriter"]{overflow:hidden;white-space:nowrap;clip-path:inset(0 100% 0 0);animation:dm-type 2s steps(28,end) forwards}.dm-animate[data-animation="textReveal"],.dm-animate[data-animation="clipReveal"],.dm-animate[data-animation="revealMask"]{clip-path:inset(0 0 100% 0);animation:dm-reveal 1s ease forwards}.dm-animate[data-animation="scaleUp"]{animation-name:dm-scale}.dm-animate[data-animation="bounceIn"]{animation-name:dm-bounce}.dm-animate[data-animation="wave"]{animation-name:dm-wave}.dm-animate[data-animation="shimmer"]{animation-name:dm-shimmer}.dm-animate[data-animation="gradientShift"]{background-size:220% 220%;animation:dm-gradient 4s ease infinite}.dm-animate[data-animation="parallax"]{animation:dm-parallax 6s ease-in-out infinite alternate}.dm-animate[data-animation="zoomIn"]{animation-name:dm-zoom}.dm-animate[data-animation="zoomOut"]{animation-name:dm-zoom-out}.dm-animate[data-animation="kenBurns"]{animation:dm-ken 9s ease-in-out infinite alternate}.dm-animate[data-animation="panLeft"]{animation-name:dm-pan-left}.dm-animate[data-animation="panRight"]{animation-name:dm-pan-right}.dm-animate[data-animation="float"],.dm-animate[data-animation="levitate"]{animation:dm-float 4s ease-in-out infinite}.dm-animate[data-animation="tilt3D"]{animation:dm-tilt 5s ease-in-out infinite alternate}.dm-animate[data-animation="flipIn"]{animation-name:dm-flip}.dm-animate[data-animation="grayscaleToColor"]{filter:grayscale(1);animation:dm-color 1.2s ease forwards}.dm-animate[data-animation="wipeRight"]{clip-path:inset(0 100% 0 0);animation:dm-wipe 1s ease forwards}.dm-animate[data-animation="hoverZoom"]:hover{transform:scale(1.06)}.dm-animate[data-animation="hoverLift"]:hover{transform:translateY(-5px)}.dm-animate[data-animation="hoverScale"]:hover{transform:scale(1.04)}.dm-animate[data-animation="pressDown"]:active{transform:scale(.96)}.dm-animate[data-animation="pulse"],.dm-animate[data-animation="heartbeat"]{animation:dm-pulse 1.8s ease-in-out infinite}.dm-animate[data-animation="ripple"]{overflow:hidden}.dm-animate[data-animation="ripple"]:active:after{content:"";position:absolute;inset:0;border-radius:inherit;background:#FFFFFF66;animation:dm-ripple .55s ease-out}.dm-animate[data-animation="shineSweep"]{overflow:hidden}.dm-animate[data-animation="shineSweep"]:after{content:"";position:absolute;inset:-20%;background:linear-gradient(110deg,transparent 35%,#FFFFFF88 50%,transparent 65%);transform:translateX(-120%);animation:dm-shine 2.5s infinite}.dm-animate[data-animation="borderGlow"]{box-shadow:0 0 0 1px var(--accent),0 0 18px #C45A3633}.dm-animate[data-animation="slideFill"]{background-image:linear-gradient(90deg,var(--accent) 50%,transparent 50%);background-size:200% 100%;animation:dm-fill 1.2s ease forwards}.dm-animate[data-animation="bounceHover"]:hover{animation:dm-bounce-hover .55s ease}.dm-animate[data-animation="jiggle"],.dm-animate[data-animation="wobble"]{animation:dm-wobble .7s ease-in-out infinite alternate}.dm-animate[data-animation="morphRadius"]{animation:dm-radius 3s ease-in-out infinite alternate}
@keyframes dm-fade{to{opacity:1}}@keyframes dm-fade-up{from{opacity:0;transform:translateY(22px)}to{opacity:1;transform:translateY(0)}}@keyframes dm-fade-down{from{opacity:0;transform:translateY(-22px)}to{opacity:1;transform:translateY(0)}}@keyframes dm-fade-left{from{opacity:0;transform:translateX(22px)}to{opacity:1;transform:translateX(0)}}@keyframes dm-fade-right{from{opacity:0;transform:translateX(-22px)}to{opacity:1;transform:translateX(0)}}@keyframes dm-scale{from{opacity:0;transform:scale(.78)}to{opacity:1;transform:scale(1)}}@keyframes dm-bounce{0%{opacity:0;transform:scale(.6)}65%{opacity:1;transform:scale(1.06)}100%{transform:scale(1)}}@keyframes dm-blur{from{opacity:0;filter:blur(14px)}to{opacity:1;filter:blur(0)}}@keyframes dm-shimmer{from{filter:brightness(.85)}to{filter:brightness(1.18)}}@keyframes dm-gradient{0%,100%{background-position:0% 50%}50%{background-position:100% 50%}}@keyframes dm-type{to{clip-path:inset(0 0 0 0)}}@keyframes dm-wave{0%,100%{transform:translateY(0)}50%{transform:translateY(-7px)}}@keyframes dm-parallax{from{transform:translate3d(-1.5%,1%,0) scale(1.02)}to{transform:translate3d(1.5%,-1%,0) scale(1.06)}}@keyframes dm-zoom{from{opacity:0;transform:scale(.75)}to{opacity:1;transform:scale(1)}}@keyframes dm-zoom-out{from{opacity:0;transform:scale(1.2)}to{opacity:1;transform:scale(1)}}@keyframes dm-ken{to{transform:scale(1.12) translateX(-2%)}}@keyframes dm-pan-left{from{transform:translateX(8%)}to{transform:translateX(-4%)}}@keyframes dm-pan-right{from{transform:translateX(-8%)}to{transform:translateX(4%)}}@keyframes dm-float{50%{transform:translateY(-10px)}}@keyframes dm-tilt{to{transform:perspective(700px) rotateY(7deg) rotateX(-4deg)}}@keyframes dm-flip{from{opacity:0;transform:rotateY(-90deg)}to{opacity:1;transform:rotateY(0)}}@keyframes dm-color{to{filter:grayscale(0)}}@keyframes dm-wipe{to{clip-path:inset(0 0 0 0)}}@keyframes dm-pulse{50%{transform:scale(1.035)}}@keyframes dm-wobble{to{transform:rotate(2deg)}}@keyframes dm-shine{to{transform:translateX(120%)}}@keyframes dm-fill{to{background-position:-100% 0}}@keyframes dm-radius{to{border-radius:4px}}@keyframes dm-reveal{to{clip-path:inset(0 0 0 0)}}@keyframes dm-rgb-hue{to{filter:hue-rotate(360deg)}}@keyframes dm-ripple{from{transform:scale(.1);opacity:.8}to{transform:scale(1.8);opacity:0}}@keyframes dm-bounce-hover{0%,100%{transform:translateY(0)}45%{transform:translateY(-8px)}70%{transform:translateY(2px)}}
@media(min-width:700px){.dm-mobile{display:none}.dm-desktop{display:block}}@media(max-width:699px){.dm-desktop{display:none}}
@media(prefers-reduced-motion:reduce){*,*:before,*:after{animation-duration:.01ms!important;animation-iteration-count:1!important;scroll-behavior:auto!important;transition-duration:.01ms!important}}
$fontFaces
""".trimIndent()
    }

    private fun js(): String = """
(()=>{'use strict';
const popup=document.getElementById('dm-popup'),popupContent=document.getElementById('dm-popup-content');
function closePopup(){popup.classList.remove('open');popup.setAttribute('aria-hidden','true')}
document.querySelector('.dm-popup-close')?.addEventListener('click',closePopup);
popup?.addEventListener('click',e=>{if(e.target===popup)closePopup()});
document.addEventListener('keydown',e=>{if(e.key==='Escape')closePopup()});
document.querySelectorAll('[data-action]').forEach(el=>el.addEventListener('click',()=>{
 const action=el.dataset.action||'none',value=el.dataset.value||'';
 if(action==='url'&&value){let u=value;if(!/^[a-z][a-z0-9+.-]*:\/\//i.test(u))u='https://'+u;window.open(u,'_blank','noopener,noreferrer')}
 else if((action==='page'||action==='scroll')&&value){document.getElementById(value.replace(/^#/,'').replace(/^el_/,'el_'))?.scrollIntoView({behavior:'smooth',block:'center'})}
 else if(action==='popup'){popupContent.textContent=value||' ';popup.classList.add('open');popup.setAttribute('aria-hidden','false')}
 else if(action==='closePopup'){closePopup()}
 else if(action==='back'){history.back()}
 else if(action==='email'&&value){location.href='mailto:'+value}
 else if(action==='download'&&value){const a=document.createElement('a');a.href=value;a.download='';a.click()}
}));
document.querySelectorAll('.dm-carousel').forEach(carousel=>{
 const slides=[...carousel.querySelectorAll('.dm-slide')];if(!slides.length)return;
 let index=0,startX=0,startY=0,lastX=0,lastTime=0,velocity=0;
 const style=carousel.dataset.carouselStyle||'coverflow';
 const wrap=n=>(n+slides.length)%slides.length;
 const show=()=>{slides.forEach((s,i)=>{let d=i-index;if(d>slides.length/2)d-=slides.length;if(d< -slides.length/2)d+=slides.length;const a=Math.abs(d);s.classList.toggle('active',d===0);s.style.opacity=a>2?'0':String(1-Math.max(0,a-1)*.35);s.style.zIndex=String(20-a);s.style.pointerEvents=d===0?'auto':'none';
 let transform='';
 if(style==='coverflow')transform='translateX('+(d*43)+'%) perspective(850px) rotateY('+(-d*34)+'deg) scale('+(1-Math.min(a,.9)*.16)+')';
 else if(style==='parallax')transform='translateX('+(d*90)+'%) scale('+(d===0?1:0.92)+')';
 else if(style==='scale-center')transform='translateX('+(d*92)+'%) scale('+(d===0?1:0.78)+')';
 else if(style==='momentum')transform='translateX('+(d*100)+'%)';
 else if(style==='card-stack')transform='translate('+(d*12)+'px,'+(a*8)+'px) rotate('+(d*3)+'deg) scale('+(1-a*.055)+')';
 else if(style==='ken-burns')transform='translateX('+(d*100)+'%)';
 else if(style==='curtain')transform='translateX('+(d*100)+'%)';
 else if(style==='marquee')transform='translateX('+(d*100)+'%)';
 else if(style==='cube')transform='rotateY('+(d*90)+'deg) translateZ('+(carousel.clientWidth/2)+'px)';
 else if(style==='flip')transform='rotateY('+(d*90)+'deg) scale('+(d===0?1:.92)+')';
 else if(style==='depth')transform='translateX('+(d*62)+'%) translateZ('+(-a*90)+'px) scale('+(1-a*.12)+') rotateY('+(-d*12)+'deg)';
 else if(style==='vertical-snap')transform='translateY('+(d*100)+'%)';
 else transform='translateX('+(d*100)+'%)';
 s.style.transform=transform;s.style.clipPath=style==='curtain'&&d!==0?'inset(0 0 0 100%)':'none';
 const img=s.querySelector('img');if(img&&style==='parallax')img.style.transform='translateX('+(d*-12)+'px) scale(1.08)';
 if(img&&style==='ken-burns'&&d===0)img.style.animation='dm-ken 8s ease-in-out infinite alternate';else if(img)img.style.animation='none';
 });};
 const next=()=>{index=wrap(index+1);show()},prev=()=>{index=wrap(index-1);show()};
 carousel.querySelector('.dm-prev')?.addEventListener('click',prev);carousel.querySelector('.dm-next')?.addEventListener('click',next);
 carousel.addEventListener('pointerdown',e=>{startX=e.clientX;startY=e.clientY;lastX=startX;lastTime=performance.now();velocity=0;carousel.setPointerCapture?.(e.pointerId)});
 carousel.addEventListener('pointermove',e=>{if(!startX)return;const now=performance.now();velocity=(e.clientX-lastX)/Math.max(1,now-lastTime);lastX=e.clientX;lastTime=now});
 carousel.addEventListener('pointerup',e=>{if(!startX)return;const dx=e.clientX-startX,dy=e.clientY-startY;if(Math.abs(dx)>35&&Math.abs(dx)>Math.abs(dy)){const steps=Math.abs(dx)>carousel.clientWidth*.85&&Math.abs(velocity)>.8?2:1;index=wrap(index+(dx<0?steps:-steps));show()}startX=0});
 if(style==='marquee'&&slides.length>1){const timer=setInterval(next,2600);carousel.addEventListener('mouseenter',()=>clearInterval(timer),{once:true})}
 show();
});
const io=('IntersectionObserver'in window)?new IntersectionObserver(entries=>entries.forEach(e=>{if(e.isIntersecting){e.target.classList.add('dm-in-view');io.unobserve(e.target)}}),{threshold:.12}):null;
document.querySelectorAll('.dm-animate').forEach(el=>{if(io)io.observe(el);else el.style.opacity='1'});
})();
""".trimIndent()

    private fun esc(value: String): String = value
        .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        .replace("\"", "&quot;").replace("'", "&#39;")
}

package cl.glowteddy.channelmanager

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.io.BufferedReader

private val M3U_ATTRIBUTE_PATTERN = Regex("""([A-Za-z0-9_-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s]*))""")

data class Channel(
    var name:String, var url:String, var category:String, var language:String,
    var check:String="Sin comprobar", var latencyMs:Long=-1L
)

class MainActivity:Activity(){
 private val bg=Color.rgb(9,13,24); private val panel=Color.rgb(17,25,42); private val mint=Color.rgb(66,245,197); private val muted=Color.rgb(151,166,190)
 private val channels= mutableListOf<Channel>(); private val pool=Executors.newFixedThreadPool(12); private val io=Executors.newSingleThreadExecutor(); private val saveVersion=AtomicInteger(0)
 private lateinit var statusTitle:TextView; private lateinit var statusDetail:TextView; private lateinit var channelArea:LinearLayout; private lateinit var searchBox:EditText; private lateinit var verifyButton:Button
 @Volatile private var running=false; private var generation=0; private var expandedCategory:String?=null; private val picker=4101; private val exportPicker=4102
 private val prefs by lazy { getSharedPreferences("glow_channel_manager_state", MODE_PRIVATE) }
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);window.statusBarColor=bg;window.navigationBarColor=bg;restoreState();setContentView(screen());if(channels.isNotEmpty()){statusTitle.text=channels.size.toString()+" canales recuperados";statusDetail.text="Se restauró tu sesión guardada.";verifyButton.isEnabled=true;render()}}
 override fun onStop(){saveState();super.onStop()}
 override fun onDestroy(){generation++;pool.shutdownNow();saveState();io.shutdown();super.onDestroy()}
 private fun saveState(async:Boolean=false){val version=saveVersion.incrementAndGet();val snapshot=channels.map{it.copy(check=if(it.check=="En cola")"Pendiente" else it.check)};val write={if(version==saveVersion.get())try{val a=JSONArray();snapshot.forEach{c->a.put(JSONObject().put("name",c.name).put("url",c.url).put("category",c.category).put("language",c.language).put("check",c.check).put("latency",c.latencyMs))};prefs.edit().putString("channels",a.toString()).commit()}catch(_:Exception){}};if(async){try{io.execute{write()}}catch(_:Exception){}}else write()}
 private fun restoreState(){try{val a=JSONArray(prefs.getString("channels","[]"));for(i in 0 until a.length()){val o=a.getJSONObject(i);channels.add(Channel(o.optString("name"),o.optString("url"),o.optString("category","Sin categoría"),o.optString("language","No identificado"),o.optString("check","Sin comprobar"),o.optLong("latency",-1L)))}}catch(_:Exception){channels.clear()}}
 private fun screen():View{
  val root=LinearLayout(this).apply{orientation=1;setPadding(dp(18),dp(22),dp(18),dp(24));setBackgroundColor(bg)}
  root.addView(txt("GLOW / CHANNEL MANAGER",12,mint,true));root.addView(txt("Centro de control IPTV",25,Color.WHITE,true));root.addView(txt("Tu trabajo se guarda automáticamente.",14,muted,false))
  val panelBox=LinearLayout(this).apply{orientation=1;setPadding(dp(14),dp(14),dp(14),dp(14));setBackgroundColor(panel)}
  panelBox.addView(txt("ESTADO DE LA LISTA",11,mint,true));statusTitle=txt("Listo para importar",18,Color.WHITE,true);statusDetail=txt("Importa una lista M3U/M3U8.",13,muted,false);panelBox.addView(statusTitle);panelBox.addView(statusDetail);root.addView(panelBox,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(18)})
  root.addView(section("HERRAMIENTAS"));root.addView(button("＋ Importar M3U / M3U8"){pick()})
  root.addView(button("↧ Guardar nueva lista M3U8"){exportM3u()})
  root.addView(button("✓ Exportar solo canales disponibles"){exportOnlineM3u()})
  verifyButton=button("◎ Verificar online / offline"){verify()};verifyButton.isEnabled=channels.isNotEmpty();root.addView(verifyButton)
  root.addView(button("▦ Clasificar y editar categorías"){editCategories()})
  root.addView(button("✦ Auto-organizar categorías"){autoOrganizeCategories()})
  root.addView(button("⧉ Mostrar duplicados"){duplicates()})
  root.addView(button("✓ Limpiar duplicados y priorizar canales online"){cleanDuplicates()})
  root.addView(section("CANALES"));searchBox=EditText(this).apply{hint="Buscar nombre, categoría, idioma o estado";setHintTextColor(muted);setTextColor(Color.WHITE);textSize=14f;setSingleLine(true);setPadding(dp(12),dp(8),dp(12),dp(8));setBackgroundColor(panel);addTextChangedListener(object:android.text.TextWatcher{override fun beforeTextChanged(s:CharSequence?,st:Int,c:Int,a:Int){};override fun onTextChanged(s:CharSequence?,st:Int,b:Int,c:Int){render()};override fun afterTextChanged(s:android.text.Editable?){}})}
  root.addView(searchBox,LinearLayout.LayoutParams(-1,dp(48)));channelArea=LinearLayout(this).apply{orientation=1};root.addView(channelArea)
  root.addView(section("QUÉ COMPRUEBA"));root.addView(txt("Disponible = se recibieron bytes del flujo o de un segmento HLS. Offline = dirección inexistente (404/410) o DNS. Bloqueado = HTTP 403/HTML de acceso. Requiere acceso = HTTP 401. Error temporal = timeout, SSL o servidor 5xx; se reintenta una vez. Las listas HLS se validan y se prueba su primer segmento. RTMP/RTSP no se comprueban. Rendimiento alto ≤500 ms, medio 501–1500 ms, bajo >1500 ms.",13,muted,false))
  render();return ScrollView(this).apply{isFillViewport=true;setBackgroundColor(bg);addView(root)}
 }
 private fun exportOnlineM3u(){
  val online=channels.filter{it.check=="Online"}
  if(online.isEmpty()){toast("No hay canales confirmados Online. Primero ejecuta la verificación.");return}
  AlertDialog.Builder(this).setTitle("Crear lista limpia")
   .setMessage("Se exportarán únicamente ${online.size} fuentes marcadas Online. La lista de trabajo original no se modificará. Las fuentes temporales, bloqueadas y no comprobadas quedarán fuera.")
   .setPositiveButton("Exportar"){_,_->
    val i=Intent(Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="application/x-mpegURL";putExtra(Intent.EXTRA_TITLE,"Glow-Lista-Solo-Online.m3u8")}
    startActivityForResult(i,exportPicker+10)
   }.setNegativeButton("Cancelar",null).show()
 }
 private fun exportM3u(){if(channels.isEmpty()){toast("No hay canales para exportar");return};val i=Intent(Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="application/x-mpegURL";putExtra(Intent.EXTRA_TITLE,"Glow-Lista-editada.m3u8")};startActivityForResult(i,exportPicker)}
 private fun pick(){val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="*/*";putExtra(Intent.EXTRA_MIME_TYPES,arrayOf("audio/x-mpegurl","application/vnd.apple.mpegurl","text/plain","application/octet-stream"))};startActivityForResult(i,picker)}
 @Deprecated("Document picker callback")
 override fun onActivityResult(req:Int,res:Int,data:Intent?){super.onActivityResult(req,res,data);if(res!=RESULT_OK)return;val uri=data?.data?:return
  if(req==exportPicker||req==exportPicker+10){val snapshot=if(req==exportPicker+10)channels.filter{it.check=="Online"}.map{it.copy()}else channels.map{it.copy()};io.execute{try{contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use{w->w.write("#EXTM3U\n");snapshot.forEach{c->val n=c.name.replace("\""," ");val cat=c.category.replace("\""," ");val lang=c.language.replace("\""," ");val languageAttr=if(lang.isNotBlank())" tvg-language=\"$lang\"" else "";w.write("#EXTINF:-1 tvg-name=\"$n\"$languageAttr group-title=\"$cat\",$n\n");w.write(c.url+"\n")}};runOnUiThread{toast("Nueva lista M3U8 guardada ("+snapshot.size+" canales)")}}catch(e:Exception){runOnUiThread{toast("Error al guardar M3U8: "+(e.localizedMessage?:"sin detalles"))}}};return}
  if(req!=picker)return
  try{generation++;running=false;verifyButton.isEnabled=false;verifyButton.text="Importando…";statusTitle.text="Leyendo lista M3U";statusDetail.text="Procesando sin bloquear la pantalla…";io.execute{try{val parsed=contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use{parse(it)}?:emptyList();runOnUiThread{channels.clear();channels.addAll(parsed);saveState(true);statusTitle.text=channels.size.toString()+" canales cargados";statusDetail.text=channels.map{it.category}.distinct().size.toString()+" categorías detectadas";searchBox.setText("");verifyButton.isEnabled=channels.isNotEmpty();verifyButton.text="◎ Verificar online / offline";render();toast("Lista importada y guardada")}}catch(e:Exception){runOnUiThread{verifyButton.isEnabled=channels.isNotEmpty();verifyButton.text="◎ Verificar online / offline";toast("Error al leer: "+(e.localizedMessage?:"archivo no válido"))}}}}catch(e:Exception){verifyButton.isEnabled=channels.isNotEmpty();toast("No se pudo iniciar la importación")}
 }
 private fun parse(reader:BufferedReader):List<Channel>{val out=mutableListOf<Channel>();var name="";var group="Sin categoría";var lang="";var first=true
  reader.lineSequence().forEach{rawLine->val line=if(first){first=false;rawLine.removePrefix("\uFEFF").trim()}else rawLine.trim();if(line.isEmpty())return@forEach
   if(line.startsWith("#EXTINF",true)){val comma=extComma(line);val meta=if(comma>=0)line.substring(0,comma)else line;name=if(comma>=0)line.substring(comma+1).trim()else attr(meta,"tvg-name");group=attr(meta,"group-title").ifBlank{"Sin categoría"};lang=attr(meta,"tvg-language").ifBlank{attr(meta,"language")}}
   else if(!line.startsWith("#")&&(line.startsWith("http://",true)||line.startsWith("https://",true)||line.startsWith("rtmp://",true)||line.startsWith("rtsp://",true))){val n=name.ifBlank{"Canal "+(out.size+1)};out.add(Channel(n,line,automaticCategory(group,n),detectLanguage(n,group,lang)));name="";group="Sin categoría";lang=""}
  };return out
 }
 private fun extComma(s:String):Int{var q:Char?=null;for(i in s.indices){val c=s[i];if((c=='"'||c.code==39)&&(q==null||q==c))q=if(q==null)c else null else if(c==','&&q==null)return i};return -1}
 private fun attr(s:String,k:String):String{val m=M3U_ATTRIBUTE_PATTERN.findAll(s).firstOrNull{it.groupValues[1].equals(k,true)}?:return "";return(m.groups[2]?.value?:m.groups[3]?.value?:m.groups[4]?.value?:"").trim()}
 private fun automaticCategory(raw:String,name:String):String{
  val source=raw.trim().lowercase(Locale.ROOT)
  val text=(raw+" "+name).lowercase(Locale.ROOT)
  val normalized=source.replace("_"," ").replace("-"," ").replace(Regex("\\s+")," ").trim()
  val rules=listOf(
   "Deportes" to listOf("sport","deporte","futbol","fútbol","football","soccer","liga","espn","fox sports","tnt sport","directv sports","bein","dazn","tennis","tenis","basket","nba","ufc","formula 1","f1"),
   "Noticias" to listOf("news","noticia","noticias","24 horas","cnn","bbc news","ntn24","breaking"),
   "Cine y series" to listOf("movie","movies","cine","cinema","film","pelicula","película","series","series tv","hbo","cinemax","paramount","warner","studio","fx "),
   "Infantil" to listOf("kids","kid","infantil","children","cartoon","nick","disney junior","baby tv","boomerang","toon","junior"),
   "Música" to listOf("music","musica","música","mtv","vh1","vevo","concert","radio music"),
   "Documentales" to listOf("document","discovery","national geographic","nat geo","history","historia","animal planet","wild","science"),
   "Entretenimiento" to listOf("entertain","variedades","reality","show","comedia","comedy","lifestyle","cocina","food","travel","viajes"),
   "Religión" to listOf("relig","iglesia","church","gospel","cristian","catol","evangel"),
   "Regionales" to listOf("regional","local","chile","chileno","argentina","mexico","méxico","peru","perú","colombia","españa","espanha")
  )
  val generic=listOf("","sin categoría","sin categoria","general","otros","other","uncategorized","undefined","null","default","tv")
  if(normalized.isNotBlank()&&normalized !in generic){
   for((category,keys) in rules) if(keys.any{normalized.contains(it)}) return category
   return raw.trim().replace(Regex("\\s+")," ").split(" ").joinToString(" "){word->word.replaceFirstChar{if(it.isLowerCase())it.titlecase(Locale.ROOT)else it.toString()}}
  }
  for((category,keys) in rules) if(keys.any{text.contains(it)}) return category
  return "General"
 }
 private fun autoOrganizeCategories(){
  if(channels.isEmpty()){toast("Primero importa una lista");return}
  val before=channels.map{it.category}.distinct().size
  var changed=0
  channels.forEach{ch->val next=automaticCategory(ch.category,ch.name);if(next!=ch.category){ch.category=next;changed++}}
  saveState(true)
  val after=channels.map{it.category}.distinct().size
  statusTitle.text="Categorías organizadas"
  statusDetail.text="$changed canales revisados • $after categorías finales"
  render()
  toast("Organización automática lista: $changed canales ajustados")
 }
 private fun detectLanguage(n:String,g:String,m:String):String{if(m.isNotBlank())return normalizeLanguage(m);val v=(n+" "+g).lowercase(Locale.ROOT);return when{listOf("español","spanish","latino","chile","mexico","argentina","es-la","spa").any{v.contains(it)}->"Español (estimado)";listOf("english","usa"," uk ","eng").any{v.contains(it)}->"Inglés (estimado)";listOf("portugu","brasil","brazil","por").any{v.contains(it)}->"Portugués (estimado)";listOf("french","français","francia","fra").any{v.contains(it)}->"Francés (estimado)";listOf("deutsch","german","alemán").any{v.contains(it)}->"Alemán (estimado)";else->"No identificado"}}
 private fun normalizeLanguage(s:String):String{val v=s.trim().lowercase(Locale.ROOT);return when{v in listOf("es","spa","español","spanish","es-419","es_mx","española")->"Español";v in listOf("en","eng","english")->"Inglés";v in listOf("pt","por","portuguese","português")->"Portugués";v in listOf("fr","fra","fre","french","français")->"Francés";v in listOf("de","deu","ger","german","deutsch")->"Alemán";else->s.trim()}}
 private fun editCategories(){if(channels.isEmpty()){toast("Primero importa una lista");return};val cats=channels.map{it.category}.distinct().sorted();val pick=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,cats)}
  val newName=EditText(this).apply{hint="Nuevo nombre de categoría"}
  val lang=EditText(this).apply{hint="Idioma para todos (ej. Español, Inglés)"}
  val box=LinearLayout(this).apply{orientation=1;setPadding(dp(20),dp(8),dp(20),0);addView(txt("Categoría a modificar",13,muted,true));addView(pick);addView(newName);addView(lang)}
  AlertDialog.Builder(this).setTitle("Editar categoría en bloque").setView(box).setMessage("Los cambios se aplicarán a todos los canales de la categoría elegida. La lista original no se sobrescribe; puedes seguir editando aquí.")
   .setPositiveButton("Aplicar"){_,_->val from=pick.selectedItem?.toString()?:return@setPositiveButton;val to=newName.text.toString().trim();val l=lang.text.toString().trim();var changed=0;channels.filter{it.category==from}.forEach{c->if(to.isNotBlank())c.category=to;if(l.isNotBlank())c.language=normalizeLanguage(l);changed++};saveState();statusDetail.text="$changed canales actualizados en $from";render();toast("Cambios guardados")}
   .setNegativeButton("Cancelar",null).show()
 }
 private fun verify(){
  if(running||channels.isEmpty())return
  running=true
  startService(Intent(this,ScanForegroundService::class.java))
  val token=++generation
  if(channels.none{it.check=="En cola"||it.check=="Pendiente"||it.check=="Sin comprobar"})channels.forEach{it.check="En cola";it.latencyMs=-1L}
  channels.filter{it.check=="En cola"||it.check=="Pendiente"||it.check=="Sin comprobar"}.forEach{it.check="En cola"}
  val pending=channels.filter{it.check=="En cola"}
  if(pending.isEmpty()){running=false;stopService(Intent(this,ScanForegroundService::class.java));verifyButton.isEnabled=true;verifyButton.text="↻ Volver a verificar";return}
  verifyButton.isEnabled=false;verifyButton.text="Verificando…"
  statusTitle.text="Verificando "+channels.count{it.check=="Online"||it.check=="Offline"||it.check=="No compatible"}+" / "+channels.size
  statusDetail.text="12 conexiones paralelas • comprobación de contenido y reintento selectivo"
  saveState(true);render()
  startScanWorkers(token,pending)
 }
 private fun startScanWorkers(token:Int,pending:List<Channel>){
  runVerificationPass(token,pending,1,0)
 }
 private fun runVerificationPass(token:Int,targets:List<Channel>,pass:Int,discardedAfterFirst:Int){
  if(token!=generation||!running)return
  if(targets.isEmpty()){
   finishVerification(token,discardedAfterFirst)
   return
  }
  val next=AtomicInteger(0)
  val completed=AtomicInteger(0)
  repeat(12){
   pool.submit{
    while(token==generation&&running){
     val index=next.getAndIncrement()
     if(index>=targets.size)break
     val channel=targets[index]
     val result=probe(channel.url)
     runOnUiThread{
      if(token!=generation||!running)return@runOnUiThread
      channel.check=result.first
      channel.latencyMs=result.second
      val done=completed.incrementAndGet()
      if(done%24==0||done==targets.size){
       val on=targets.count{it.check=="Online"}
       val off=targets.count{it.check=="Offline"}
       val temp=targets.count{it.check=="Error temporal"}
       val blocked=targets.count{it.check=="Bloqueado"||it.check=="Requiere acceso"}
       val na=targets.count{it.check=="No compatible"}
       statusTitle.text=if(pass==1)"Primera comprobación: $done / ${targets.size}" else "Recomprobación final: $done / ${targets.size}"
       statusDetail.text="Online: $on • Offline: $off • Temporales: $temp • Bloqueados/acceso: $blocked • No compatibles: $na"
       saveState(true)
       render()
      }
      if(done==targets.size){
       if(pass==1){
        val retry=targets.filter{it.check=="Error temporal"}
        val rejected=targets.size-retry.size
        if(retry.isEmpty())finishVerification(token,rejected)
        else{
         retry.forEach{it.check="En cola";it.latencyMs=-1L}
         statusTitle.text="Segunda comprobación iniciada"
         statusDetail.text="Confirmando nuevamente ${retry.size} respuestas para reducir falsos offline."
         saveState(true)
         render()
         runVerificationPass(token,retry,2,rejected)
        }
       }else finishVerification(token,discardedAfterFirst)
      }
     }
    }
   }
  }
 }
 private fun finishVerification(token:Int,discardedAfterFirst:Int){
  if(token!=generation)return
  val removedOffline=removeOfflineAlternatives()
  val online=channels.count{it.check=="Online"}
  val offline=channels.count{it.check=="Offline"}
  val temporary=channels.count{it.check=="Error temporal"}
  val blocked=channels.count{it.check=="Bloqueado"}
  val auth=channels.count{it.check=="Requiere acceso"}
  val unsupported=channels.count{it.check=="No compatible"}
  running=false
  stopService(Intent(this,ScanForegroundService::class.java))
  verifyButton.isEnabled=true
  verifyButton.text="↻ Volver a verificar"
  statusTitle.text="Verificación final terminada"
  val high=channels.count{it.check=="Online"&&it.latencyMs in 0..500}
  val medium=channels.count{it.check=="Online"&&it.latencyMs in 501..1500}
  val low=channels.count{it.check=="Online"&&it.latencyMs>1500}
  statusDetail.text="$online disponibles • $offline offline • $blocked bloqueados • $auth requieren acceso • $temporary errores temporales • $unsupported no compatibles • Rendimiento: $high alto / $medium medio / $low bajo."
  saveState()
  render()
  toast("Escaneo terminado: $online disponibles • $removedOffline alternativas offline retiradas • $offline offline restantes sin alternativa online.")
 }
 private fun elapsedMs(start:Long)=(System.nanoTime()-start)/1_000_000
 private fun httpFailure(code:Int):String=when(code){
  401->"Requiere acceso"
  403->"Bloqueado"
  404,410->"Offline"
  408,425,429->"Error temporal"
  in 500..599->"Error temporal"
  else->"Offline"
 }
 private fun probe(address:String):Pair<String,Long>{
  if(!address.startsWith("http://",true)&&!address.startsWith("https://",true))return Pair("No compatible",-1)
  return probeHttp(address,0)
 }
 private fun probeHttp(address:String,depth:Int):Pair<String,Long>{
  val start=System.nanoTime();var connection:HttpURLConnection?=null
  return try{
   connection=URL(address).openConnection() as HttpURLConnection
   connection.requestMethod="GET";connection.connectTimeout=5000;connection.readTimeout=4500
   connection.instanceFollowRedirects=true;connection.useCaches=false
   connection.setRequestProperty("Range","bytes=0-65535")
   connection.setRequestProperty("Accept","*/*")
   connection.setRequestProperty("Accept-Encoding","identity")
   connection.setRequestProperty("User-Agent","VLC/3.0 GlowChannelManager/0.7")
   val code=connection.responseCode
   if(code !in 200..299)Pair(httpFailure(code),elapsedMs(start))
   else{
    val contentType=connection.contentType?.lowercase(Locale.ROOT)?:""
    val buffer=ByteArray(65536)
    val count=connection.inputStream.use{it.read(buffer)}
    if(count<=0)Pair("Offline",elapsedMs(start))
    else{
     val body=String(buffer,0,count,Charsets.UTF_8).trimStart('\uFEFF',' ','\n','\r','\t')
     when{
      contentType.contains("text/html")&&!body.startsWith("#EXTM3U",true)&&!body.startsWith("<MPD",true)->Pair("Bloqueado",elapsedMs(start))
      body.startsWith("#EXTM3U",true)->{
       val uris=body.lineSequence().map{it.trim()}.filter{it.isNotEmpty()&&!it.startsWith("#")}.take(3).toList()
       if(uris.isEmpty())Pair("Offline",elapsedMs(start))
       else{
        var best="Offline"
        for(uri in uris){
         val child=try{URL(URL(address),uri).toString()}catch(_:Exception){continue}
         val path=child.substringBefore('?').substringBefore('#')
         val result=if(depth<3&&path.endsWith(".m3u8",true))probeHttp(child,depth+1)else probeSegment(child)
         if(result.first=="Online"){best="Online";break}
         if(result.first=="Error temporal"||result.first=="Bloqueado"||result.first=="Requiere acceso")best=result.first
        }
        Pair(best,elapsedMs(start))
       }
      }
      body.startsWith("<MPD",true)||body.contains("<MPD",true)->{
       val valid=body.contains("SegmentTemplate")||body.contains("SegmentList")||body.contains("SegmentBase")||body.contains("BaseURL")
       Pair(if(valid)"Online" else "Offline",elapsedMs(start))
      }
      body.startsWith("<")||contentType.contains("text/html")->Pair("Bloqueado",elapsedMs(start))
      else->Pair("Online",elapsedMs(start))
     }
    }
   }
  }catch(_:java.net.SocketTimeoutException){Pair("Error temporal",elapsedMs(start))}
   catch(_:java.net.UnknownHostException){Pair("Offline",elapsedMs(start))}
   catch(_:java.net.ConnectException){Pair("Offline",elapsedMs(start))}
   catch(_:javax.net.ssl.SSLException){Pair("Error temporal",elapsedMs(start))}
   catch(_:Exception){Pair("Error temporal",elapsedMs(start))}
  finally{connection?.disconnect()}
 }
 private fun probeSegment(address:String):Pair<String,Long>{
  val start=System.nanoTime();var connection:HttpURLConnection?=null
  return try{
   connection=URL(address).openConnection() as HttpURLConnection
   connection.requestMethod="GET";connection.connectTimeout=5000;connection.readTimeout=4500
   connection.instanceFollowRedirects=true;connection.useCaches=false
   connection.setRequestProperty("Range","bytes=0-0")
   connection.setRequestProperty("Accept","*/*")
   connection.setRequestProperty("User-Agent","VLC/3.0 GlowChannelManager/0.6")
   val code=connection.responseCode
   if(code !in 200..299)Pair(httpFailure(code),elapsedMs(start))
   else{
    val first=connection.inputStream.use{it.read()}
    if(first>=0)Pair("Online",elapsedMs(start))else Pair("Error temporal",elapsedMs(start))
   }
  }catch(_:java.net.SocketTimeoutException){Pair("Error temporal",elapsedMs(start))}
   catch(_:java.net.UnknownHostException){Pair("Offline",elapsedMs(start))}
   catch(_:javax.net.ssl.SSLException){Pair("Error temporal",elapsedMs(start))}
   catch(_:Exception){Pair("Error temporal",elapsedMs(start))}
  finally{connection?.disconnect()}
 }
 private fun normalizedName(value:String):String=java.text.Normalizer.normalize(value.trim().lowercase(Locale.ROOT),java.text.Normalizer.Form.NFD)
  .replace(Regex("\\p{Mn}+"),"").replace(Regex("[^a-z0-9]+")," ").trim().replace(Regex("\\s+")," ")
 private fun normalizedUrl(value:String):String=value.trim().trimEnd('/').lowercase(Locale.ROOT)
 private fun channelFamilyName(value:String):String=normalizedName(value)
  .replace(Regex("\\b(4k|uhd|fhd|full hd|hd|sd|720p|1080p|2160p)\\b")," ")
  .replace(Regex("\\s+")," ").trim()
 private fun removeOfflineAlternatives():Int{
  val groups=channels.filter{channelFamilyName(it.name).isNotBlank()}.groupBy{channelFamilyName(it.name)}
  val remove=mutableSetOf<Channel>()
  groups.values.filter{group->group.any{it.check=="Online"}}.forEach{group->
   group.filter{it.check=="Offline"}.forEach{remove.add(it)}
  }
  if(remove.isNotEmpty()){
   channels.removeAll(remove)
   saveState(true)
  }
  return remove.size
 }
 private fun cleanDuplicates(){
  if(channels.isEmpty()){toast("Primero importa una lista");return}
  // Solo se eliminan copias de la misma URL: un mismo nombre puede tener varias fuentes legítimas.
  val groups=channels.groupBy{normalizedUrl(it.url)}.values.filter{it.size>1}
  if(groups.isEmpty()){toast("No hay URLs repetidas exactamente; los nombres repetidos se conservan como fuentes alternativas");return}
  val duplicateCount=groups.sumOf{it.size-1}
  AlertDialog.Builder(this).setTitle("Limpiar $duplicateCount copias exactas")
   .setMessage("Solo se quitarán entradas con la misma URL. Los canales con el mismo nombre pero distintas direcciones se conservarán, porque pueden ser transmisiones alternativas. Entre copias idénticas se prioriza Online y luego la menor latencia.")
   .setPositiveButton("Limpiar copias exactas"){_,_->
    var removed=0
    groups.forEach{group->
     val winner=group.sortedWith(compareBy<Channel>{if(it.check=="Online")0 else if(it.check=="Sin comprobar"||it.check=="Pendiente")1 else 2}
      .thenBy{if(it.latencyMs>=0)it.latencyMs else Long.MAX_VALUE}).first()
     group.filter{it!==winner}.forEach{channels.remove(it);removed++}
    }
    saveState(true);statusTitle.text="Copias exactas depuradas";statusDetail.text="$removed copias retiradas • ${channels.size} canales conservados"
    render();toast("Limpieza terminada: $removed copias exactas retiradas")
   }.setNegativeButton("Cancelar",null).show()
 }
 private fun duplicates(){
  if(channels.isEmpty()){toast("Primero importa una lista");return}
  channelArea.removeAllViews()
  val byName=channels.filter{normalizedName(it.name).isNotBlank()}.groupBy{normalizedName(it.name)}.values.filter{it.size>1}.sortedByDescending{it.size}
  val byUrl=channels.groupBy{normalizedUrl(it.url)}.values.filter{it.size>1}
  val extra=byName.sumOf{it.size}
  channelArea.addView(txt("Nombres repetidos: ${byName.size} grupos • ${extra} entradas",13,mint,true))
  channelArea.addView(txt("Copias exactas por URL: ${byUrl.sumOf{it.size-1}} • Las fuentes distintas no se eliminan.",12,muted,false))
  if(byName.isEmpty())channelArea.addView(txt("No hay nombres repetidos.",13,muted,false))
  byName.take(60).forEach{group->
   channelArea.addView(txt("${group.first().name} • ${group.size} coincidencias",14,Color.WHITE,true))
   group.take(8).forEach{ch->card(ch)}
   if(group.size>8)channelArea.addView(txt("… y ${group.size-8} fuentes más",12,muted,false))
  }
  if(byName.size>60)channelArea.addView(txt("Se muestran 60 grupos para mantener fluida la pantalla.",12,muted,false))
 }
 private fun render(){if(!::channelArea.isInitialized)return;channelArea.removeAllViews();val q=if(::searchBox.isInitialized)searchBox.text.toString().trim().lowercase(Locale.ROOT)else ""
  if(channels.isEmpty()){channelArea.addView(txt("Importa una lista para comenzar.",13,muted,false));return}
  val categories=channels.map{it.category}.distinct().sorted()
  val matching=channels.filter{q.isEmpty()||it.name.lowercase(Locale.ROOT).contains(q)||it.category.lowercase(Locale.ROOT).contains(q)||it.language.lowercase(Locale.ROOT).contains(q)||it.check.lowercase(Locale.ROOT).contains(q)}
  channelArea.addView(txt("Mostrando "+matching.size+" de "+channels.size+" • "+categories.size+" categorías",12,muted,true))
  categories.forEach{cat->val members=matching.filter{it.category==cat};if(q.isNotEmpty()&&members.isEmpty())return@forEach
   val row=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL;setPadding(dp(8),dp(5),dp(4),dp(5));setBackgroundColor(panel)}
   val toggle=Button(this).apply{text=(if(expandedCategory==cat)"▾ " else "▸ ")+cat+" ("+channels.count{it.category==cat}+")";isAllCaps=false;textSize=13f;setTextColor(mint);setBackgroundColor(panel);layoutParams=LinearLayout.LayoutParams(0,dp(48),1f);setOnClickListener{expandedCategory=if(expandedCategory==cat)null else cat;render()}}
   val delete=Button(this).apply{text="Eliminar";isAllCaps=false;textSize=11f;setTextColor(Color.WHITE);setBackgroundColor(Color.rgb(115,38,54));setOnClickListener{confirmDeleteCategory(cat)}}
   row.addView(toggle);row.addView(delete);channelArea.addView(row,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(7)})
   if(expandedCategory==cat||q.isNotEmpty())members.forEach{card(it)}
  }
 }
 private fun confirmDeleteCategory(category:String){val count=channels.count{it.category==category};AlertDialog.Builder(this).setTitle("Eliminar categoría").setMessage("Se eliminarán $count canales de «$category». Puedes exportar una copia M3U8 antes para conservarlos.").setPositiveButton("Eliminar"){_,_->channels.removeAll{it.category==category};if(expandedCategory==category)expandedCategory=null;saveState(true);render();statusTitle.text="Categoría eliminada";statusDetail.text="$count canales eliminados"}.setNegativeButton("Cancelar",null).show()}
 private fun performanceLabel(ch:Channel):String=when{
  ch.check=="Online"&&ch.latencyMs in 0..500->"Rendimiento alto"
  ch.check=="Online"&&ch.latencyMs in 501..1500->"Rendimiento medio"
  ch.check=="Online"&&ch.latencyMs>1500->"Rendimiento bajo"
  ch.check=="Offline"->"Offline (404 o dirección inexistente)"
  ch.check=="Bloqueado"->"Bloqueado por el servidor"
  ch.check=="Requiere acceso"->"Requiere usuario/clave"
  ch.check=="Error temporal"->"Error temporal / timeout"
  ch.check=="No compatible"->"Formato no compatible"
  else->"Rendimiento pendiente"
 }
 private fun statusColor(status:String):Int=when(status){
  "Online"->Color.rgb(46,204,113)
  "Offline"->Color.rgb(239,68,68)
  "Error temporal"->Color.rgb(250,204,21)
  "No compatible"->Color.rgb(156,163,175)
  "Bloqueado"->Color.rgb(249,115,22)
  "Requiere acceso"->Color.rgb(249,115,22)
  else->muted
 }
 private fun card(ch:Channel){
  val box=LinearLayout(this).apply{orientation=1;setPadding(dp(10),dp(9),dp(10),dp(9));setBackgroundColor(panel)}
  box.addView(txt(ch.name,14,Color.WHITE,true))
  box.addView(txt(ch.category+" • "+ch.language,12,mint,false))
  val statusRow=LinearLayout(this).apply{orientation=0;gravity=Gravity.CENTER_VERTICAL}
  val dot=TextView(this).apply{text="●";textSize=13f;setTextColor(statusColor(ch.check));setPadding(0,0,dp(7),0)}
  val latency=if(ch.latencyMs>=0)" • "+ch.latencyMs+" ms"else""
  val grade=performanceLabel(ch)
  val gradeColor=if(grade=="Rendimiento alto")mint else if(grade=="Rendimiento medio")Color.rgb(255,205,90)else muted
  statusRow.addView(dot)
  statusRow.addView(txt(ch.check+latency+" • "+grade,12,gradeColor,true))
  box.addView(statusRow)
  box.addView(txt(ch.url,10,muted,false))
  box.addView(button("✕ Eliminar este canal"){AlertDialog.Builder(this).setTitle("Eliminar canal").setMessage("¿Eliminar este canal de la lista de trabajo?").setPositiveButton("Eliminar"){_,_->channels.remove(ch);saveState(true);render();statusDetail.text="Canal eliminado"}.setNegativeButton("Cancelar",null).show()})
  channelArea.addView(box,LinearLayout.LayoutParams(-1,-2).apply{topMargin=dp(6)})
 }
 private fun section(s:String)=txt(s,11,mint,true).apply{setPadding(0,dp(22),0,dp(8))}
 private fun txt(s:String,size:Int,color:Int,bold:Boolean)=TextView(this).apply{text=s;textSize=size.toFloat();setTextColor(color);if(bold)typeface=Typeface.DEFAULT_BOLD}
 private fun button(s:String,action:()->Unit)=Button(this).apply{text=s;textSize=14f;isAllCaps=false;setTextColor(Color.WHITE);setBackgroundColor(panel);gravity=Gravity.CENTER_VERTICAL;setPadding(dp(12),dp(8),dp(12),dp(8));layoutParams=LinearLayout.LayoutParams(-1,dp(52)).apply{topMargin=dp(7)};setOnClickListener{action()}}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
 private fun dp(v:Int)=(v*resources.displayMetrics.density).toInt()
}

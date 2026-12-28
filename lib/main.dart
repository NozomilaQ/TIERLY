import 'dart:convert';
import 'dart:io';
import 'dart:ui' as ui;
import 'package:flutter/material.dart';
import 'package:flutter/rendering.dart' show RenderRepaintBoundary;
import 'package:flutter/services.dart';
import 'package:image_picker/image_picker.dart';
import 'package:path_provider/path_provider.dart';
import 'package:share_plus/share_plus.dart';
import 'package:shared_preferences/shared_preferences.dart';

const accent = Color(0xFF9B78FF);
const tierColors = [Color(0xFFFF626B),Color(0xFFFFA33D),Color(0xFFFFD84D),Color(0xFF78D66B),Color(0xFF55A9F5),Color(0xFFB78BFF),Color(0xFFE56FAF),Color(0xFF58C9AD)];

class Tier {
  Tier(this.name,this.color,[List<String>? items]):items=items??[];
  String name; Color color; List<String> items;
  Map<String,Object?> json()=>{'name':name,'color':color.toARGB32(),'items':items};
  factory Tier.parse(Map m)=>Tier((m['name']??'Tier').toString(),Color((m['color'] as num?)?.toInt()??tierColors[0].toARGB32()),(m['items'] as List? ??[]).map((e)=>e.toString()).toList());
}
class Board {
  Board(this.id,this.title,[List<String>? images,List<Tier>? tiers]):images=images??[],tiers=tiers??[];
  final String id; String title; List<String> images; List<Tier> tiers;
  Map<String,Object?> json()=>{'id':id,'title':title,'images':images,'rows':tiers.map((e)=>e.json()).toList()};
  factory Board.parse(Map m)=>Board((m['id']??DateTime.now().microsecondsSinceEpoch).toString(),(m['title']??'Untitled').toString(),(m['images'] as List? ??[]).map((e)=>e.toString()).toList(),((m['rows']??m['tiers']) as List? ??[]).whereType<Map>().map(Tier.parse).toList());
}
class Store extends ChangeNotifier {
  static const channel=MethodChannel('tierly/migration');
  late SharedPreferences prefs; final boards=<Board>[];
  bool dark=true, titles=false, haptics=true, ready=false; String language='English';
  Future<void> init() async {
    prefs=await SharedPreferences.getInstance();
    dark=prefs.getBool('tierly.dark')??true; titles=prefs.getBool('tierly.titles')??false; haptics=prefs.getBool('tierly.haptics')??true; language=prefs.getString('tierly.language')??'English';
    final saved=prefs.getString('tierly.boards.v2');
    if(saved!=null){_decode(saved);}else{
      try{final old=await channel.invokeMapMethod<String,dynamic>('readLegacyData');_decode(old?['tier_lists']?.toString()??'[]');dark=(old?['theme_mode'] as num?)?.toInt()!=0;if(boards.isNotEmpty)await save();await prefs.setBool('tierly.dark',dark);}catch(_){}
    }
    ready=true;notifyListeners();
  }
  void _decode(String raw){try{boards..clear()..addAll((jsonDecode(raw) as List).whereType<Map>().map(Board.parse));}catch(_){boards.clear();}}
  Future<void> save()async{await prefs.setString('tierly.boards.v2',jsonEncode(boards.map((e)=>e.json()).toList()));notifyListeners();}
  Future<void> set(String key,Object value)async{switch(key){case 'dark':dark=value as bool;await prefs.setBool('tierly.dark',dark);break;case 'titles':titles=value as bool;await prefs.setBool('tierly.titles',titles);break;case 'haptics':haptics=value as bool;await prefs.setBool('tierly.haptics',haptics);break;case 'language':language=value as String;await prefs.setString('tierly.language',language);break;}notifyListeners();}
}
Future<void> main()async{WidgetsFlutterBinding.ensureInitialized();final store=Store();await store.init();runApp(App(store:store));}
class App extends StatelessWidget{
  const App({super.key,required this.store});final Store store;
  @override Widget build(BuildContext context)=>AnimatedBuilder(animation:store,builder:(context,_){
    final scheme=ColorScheme.fromSeed(seedColor:accent,brightness:store.dark?Brightness.dark:Brightness.light);
    return MaterialApp(debugShowCheckedModeBanner:false,title:'TIERLY',theme:ThemeData(useMaterial3:true,colorScheme:scheme,scaffoldBackgroundColor:Colors.transparent),home:Home(store:store));
  });
}

class Home extends StatefulWidget{const Home({super.key,required this.store});final Store store;@override State<Home> createState()=>_HomeState();}
class _HomeState extends State<Home>{
  Board? opened;bool settings=false;String? expanded;final picker=ImagePicker();Store get s=>widget.store;
  Color get ink=>s.dark?const Color(0xFFF8F4FF):const Color(0xFF29233B);
  void haptic(){if(s.haptics)HapticFeedback.selectionClick();}
  Future<void> newBoard()async{
    final name=TextEditingController();String template='classic';
    final result=await showDialog<String>(context:context,builder:(ctx)=>StatefulBuilder(builder:(ctx,setD)=>GlassDialog(title:'New board',dark:s.dark,child:Column(mainAxisSize:MainAxisSize.min,children:[
      TextField(controller:name,autofocus:true,style:TextStyle(color:ink),decoration:const InputDecoration(hintText:'Board name')),
      const SizedBox(height:12),...['classic','likes','food','blank'].map((v)=>ChoiceTile(text:switch(v){'likes'=>'Love / Like / Maybe / Skip','food'=>'Snack shelf','blank'=>'Blank board',_=>'Classic · S / A / B / C / D'},selected:template==v,onTap:()=>setD(()=>template=v))),
    ]),actions:[DialogAction(text:'Cancel',onTap:()=>Navigator.pop(ctx)),DialogAction(text:'Create board',primary:true,onTap:()=>name.text.trim().isNotEmpty?Navigator.pop(ctx,template):null)])));
    if(result==null)return;
    final names=switch(result){'likes'=>['Love','Like','Maybe','Skip'],'food'=>['S','A','B','C','D'],'blank'=><String>[],_=>['S','A','B','C','D']};
    final b=Board(DateTime.now().microsecondsSinceEpoch.toString(),name.text.trim(),[],names.indexed.map((e)=>Tier(e.$2,tierColors[e.$1%tierColors.length])).toList());
    s.boards.insert(0,b);await s.save();setState(()=>expanded=null);haptic();
  }
  Future<void> pickImages(Board b)async{
    final files=await picker.pickMultiImage(imageQuality:94,maxWidth:2400);if(files.isEmpty)return;
    final dir=await getApplicationDocumentsDirectory();
    for(final f in files){final ext=f.name.contains('.')?f.name.split('.').last:'jpg';final path=dir.path+'/tierly_'+DateTime.now().microsecondsSinceEpoch.toString()+'_'+b.images.length.toString()+'.'+ext;await File(f.path).copy(path);b.images.add(path);}
    await s.save();
  }
  Future<void> deleteBoard(Board b)async{
    final yes=await showDialog<bool>(context:context,builder:(ctx)=>GlassDialog(title:'Delete board?',dark:s.dark,child:Text('“'+b.title+'” will be deleted.'),actions:[DialogAction(text:'Cancel',onTap:()=>Navigator.pop(ctx,false)),DialogAction(text:'Delete',primary:true,onTap:()=>Navigator.pop(ctx,true))]));
    if(yes==true){s.boards.removeWhere((x)=>x.id==b.id);if(expanded==b.id)expanded=null;await s.save();}
  }
  Future<void> shareBoard(Board b,GlobalKey key)async{
    try{final boundary=key.currentContext?.findRenderObject() as RenderRepaintBoundary?;if(boundary==null)return;final image=await boundary.toImage(pixelRatio:2);final data=await image.toByteData(format:ui.ImageByteFormat.png);image.dispose();if(data==null)return;final dir=await getTemporaryDirectory();final file=File(dir.path+'/TIERLY_export.png');await file.writeAsBytes(data.buffer.asUint8List());await Share.shareXFiles([XFile(file.path)],text:'Created with TIERLY');}catch(e){if(mounted)ScaffoldMessenger.of(context).showSnackBar(SnackBar(content:Text('Export failed: '+e.toString())));}
  }
  @override Widget build(BuildContext context)=>Scaffold(body:Stack(children:[const Positioned.fill(child:Aurora()),SafeArea(child:AnimatedSwitcher(duration:const Duration(milliseconds:380),transitionBuilder:(c,a)=>FadeTransition(opacity:a,child:SlideTransition(position:Tween(begin:const Offset(.025,0),end:Offset.zero).animate(a),child:c)),child:settings?Settings(key:const ValueKey('settings'),store:s,onBack:()=>setState(()=>settings=false)):opened==null?Dashboard(key:const ValueKey('home'),store:s,expanded:expanded,onNew:newBoard,onSettings:()=>setState(()=>settings=true),onExpand:(v)=>setState(()=>expanded=expanded==v?null:v),onOpen:(b)=>setState(()=>opened=b),onDelete:deleteBoard):Editor(key:ValueKey(opened!.id),store:s,board:opened!,onBack:()=>setState(()=>opened=null),onPick:()=>pickImages(opened!),onShare:(k)=>shareBoard(opened!,k),onChanged:s.save,onEdit:()=>showModalBottomSheet<void>(context:context,isScrollControlled:true,backgroundColor:Colors.transparent,builder:(_)=>TierManager(board:opened!,dark:s.dark,onChanged:s.save)))))]));
}

class Dashboard extends StatelessWidget{
 const Dashboard({super.key,required this.store,required this.expanded,required this.onNew,required this.onSettings,required this.onExpand,required this.onOpen,required this.onDelete});
 final Store store;final String? expanded;final VoidCallback onNew,onSettings;final ValueChanged<String> onExpand;final ValueChanged<Board> onOpen,onDelete;
 @override Widget build(BuildContext context){
  final dark=store.dark,ink=dark?Colors.white:const Color(0xFF29233B),muted=dark?const Color(0xFFB9B0CB):const Color(0xFF777087);
  return Column(children:[
   Expanded(child:ListView(padding:const EdgeInsets.fromLTRB(20,25,20,16),children:[
    Row(children:[const LogoMark(size:48),const SizedBox(width:11),Text('Tierly',style:TextStyle(fontSize:34,fontWeight:FontWeight.w900,letterSpacing:-1.6,color:ink))]),
    const SizedBox(height:8),Text('Your boards · '+store.boards.length.toString(),style:TextStyle(color:muted,fontSize:14,letterSpacing:.2)),const SizedBox(height:24),
    if(store.boards.isEmpty)Glass(dark:dark,child:Column(children:[const Icon(Icons.auto_awesome,color:accent,size:32),const SizedBox(height:10),Text('Your first tier list starts here',style:TextStyle(color:ink,fontWeight:FontWeight.bold)),Text('Create a board and start sorting your favorites.',style:TextStyle(color:muted,fontSize:12))])),
    ...store.boards.map((b){
     final count=b.tiers.fold<int>(0,(n,t)=>n+t.items.length);
     final allImages=b.images.isNotEmpty?b.images:b.tiers.expand((t)=>t.items).toList();
     final preview=allImages.isNotEmpty?allImages.first:null;
     return Padding(padding:const EdgeInsets.only(bottom:13),child:Glass(dark:dark,padding:const EdgeInsets.fromLTRB(13,12,13,12),radius:24,child:Column(children:[
      Row(crossAxisAlignment:CrossAxisAlignment.center,children:[
       Container(width:49,height:49,padding:const EdgeInsets.all(5),decoration:BoxDecoration(color:Colors.white.withOpacity(.075),borderRadius:BorderRadius.circular(13)),child:Column(mainAxisAlignment:MainAxisAlignment.center,children:b.tiers.take(5).map((t)=>Container(height:5,margin:const EdgeInsets.symmetric(vertical:1),decoration:BoxDecoration(color:t.color,borderRadius:BorderRadius.circular(5)))).toList())),
       const SizedBox(width:10),
       if(preview!=null)Padding(padding:const EdgeInsets.only(right:9),child:ClipRRect(borderRadius:BorderRadius.circular(8),child:Image.file(File(preview),width:38,height:43,fit:BoxFit.cover,errorBuilder:(_,__,___)=>const SizedBox(width:38,height:43,child:Icon(Icons.image_outlined,color:Colors.white54))))),
       Expanded(child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[
        Text(b.title,maxLines:1,overflow:TextOverflow.ellipsis,style:TextStyle(color:ink,fontWeight:FontWeight.w800,fontSize:15)),
        const SizedBox(height:3),Text(b.tiers.length.toString()+' tiers · '+count.toString()+' items',style:TextStyle(color:muted,fontSize:10.5)),
       ])),
       PopupMenuButton<String>(padding:EdgeInsets.zero,icon:Icon(Icons.more_horiz,color:muted,size:24),onSelected:(v){if(v=='open')onOpen(b);if(v=='delete')onDelete(b);},itemBuilder:(_)=>const[PopupMenuItem(value:'open',child:Text('Open board')),PopupMenuItem(value:'delete',child:Text('Delete'))]),
      ]),
      const SizedBox(height:9),
      ClipRRect(borderRadius:BorderRadius.circular(5),child:Row(children:b.tiers.map((t)=>Expanded(child:Container(height:4,color:t.color))).toList())),
      const SizedBox(height:8),
      Row(children:[Expanded(child:Primary(text:'↗  Open board',dark:dark,onTap:()=>onOpen(b),height:43)),const SizedBox(width:8),Expanded(child:Pill(text:'Delete',icon:Icons.delete_outline,onTap:()=>onDelete(b),dark:dark,subtle:true))]),
     ])));
    }),
   ])),
   Padding(padding:const EdgeInsets.fromLTRB(16,6,16,12),child:Row(children:[CircleAction(icon:Icons.settings_rounded,dark:dark,onTap:onSettings,size:48),const SizedBox(width:10),Expanded(child:Primary(text:'+  New board',dark:dark,onTap:onNew,height:52))]))
  ]);
 }
}
class LogoMark extends StatelessWidget{
 const LogoMark({super.key,this.size=48});final double size;
 @override Widget build(BuildContext context)=>Container(width:size,height:size,decoration:BoxDecoration(borderRadius:BorderRadius.circular(size*.34),gradient:const LinearGradient(begin:Alignment.topLeft,end:Alignment.bottomRight,colors:[Color(0xFF30214F),Color(0xFF594080)]),boxShadow:[BoxShadow(color:const Color(0xFF8C63F2).withOpacity(.22),blurRadius:18)]),child:Center(child:Transform.rotate(angle:-.08,child:Icon(Icons.layers_rounded,size:size*.48,color:const Color(0xFFFFC85A)))));
}

class Editor extends StatefulWidget{
 const Editor({super.key,required this.store,required this.board,required this.onBack,required this.onPick,required this.onShare,required this.onChanged,required this.onEdit});
 final Store store;final Board board;final VoidCallback onBack,onPick,onEdit;final ValueChanged<GlobalKey> onShare;final Future<void> Function() onChanged;
 @override State<Editor> createState()=>_EditorState();
}
class _EditorState extends State<Editor>{
 final capture=GlobalKey();Board get b=>widget.board;bool get dark=>widget.store.dark;Color get ink=>dark?Colors.white:const Color(0xFF29233B);
 Future<void> drop(String path,int i)async{b.images.remove(path);for(final t in b.tiers){t.items.remove(path);}b.tiers[i].items.add(path);await widget.onChanged();if(mounted)setState((){});if(widget.store.haptics)HapticFeedback.mediumImpact();}
 Future<void> rename()async{final c=TextEditingController(text:b.title);final v=await showDialog<String>(context:context,builder:(ctx)=>GlassDialog(title:'Rename board',dark:dark,child:TextField(controller:c,style:TextStyle(color:ink)),actions:[DialogAction(text:'Cancel',onTap:()=>Navigator.pop(ctx)),DialogAction(text:'Save',primary:true,onTap:()=>Navigator.pop(ctx,c.text.trim()))]));if(v!=null&&v.isNotEmpty){b.title=v;await widget.onChanged();if(mounted)setState((){});}}
 @override Widget build(BuildContext context)=>Column(children:[
  Expanded(child:RepaintBoundary(key:capture,child:ListView(padding:const EdgeInsets.fromLTRB(14,10,14,12),children:[
   Row(children:[CircleAction(icon:Icons.chevron_left,dark:dark,onTap:widget.onBack,size:40),const Spacer(),Pill(text:'Share',icon:Icons.ios_share,onTap:()=>widget.onShare(capture),dark:dark,compact:true)]),
   const SizedBox(height:8),GestureDetector(onLongPress:rename,child:Text(b.title,style:TextStyle(color:ink,fontSize:24,fontWeight:FontWeight.w900,letterSpacing:-.5))),const SizedBox(height:3),
   Text(b.tiers.length.toString()+' tiers · '+b.tiers.fold<int>(0,(n,t)=>n+t.items.length).toString()+' items · '+DateTime.now().day.toString()+' '+_month(DateTime.now().month),style:TextStyle(color:ink.withOpacity(.65),fontSize:10.5)),const SizedBox(height:13),
   ...b.tiers.indexed.map((e){final i=e.$1,t=e.$2;return Padding(padding:const EdgeInsets.only(bottom:7),child:DragTarget<String>(onWillAcceptWithDetails:(_)=>true,onAcceptWithDetails:(d)=>drop(d.data,i),builder:(ctx,candidates,rejected)=>AnimatedContainer(duration:const Duration(milliseconds:170),constraints:const BoxConstraints(minHeight:57),padding:const EdgeInsets.all(5),decoration:BoxDecoration(borderRadius:BorderRadius.circular(14),gradient:LinearGradient(colors:[t.color.withOpacity(dark ? .25 : .19),dark?const Color(0x99302A43):const Color(0x99FFFFFF)]),border:Border.all(color:candidates.isNotEmpty?t.color.withOpacity(.95):t.color.withOpacity(.17),width:candidates.isNotEmpty?2:1)),child:Row(crossAxisAlignment:CrossAxisAlignment.center,children:[
    Container(width:35,height:45,alignment:Alignment.center,decoration:BoxDecoration(color:t.color,borderRadius:BorderRadius.circular(9)),child:Text(t.name,style:const TextStyle(color:Color(0xFF241D30),fontWeight:FontWeight.w900,fontSize:11))),
    const SizedBox(width:7),Expanded(child:Wrap(spacing:4,runSpacing:4,children:t.items.map((p)=>DraggableThumb(path:p,dark:dark,showTitle:widget.store.titles,onRemove:()async{t.items.remove(p);b.images.add(p);await widget.onChanged();if(mounted)setState((){});})).toList())),
    if(candidates.isNotEmpty)Icon(Icons.add_circle,color:t.color,size:19),
   ]))));}),
   if(b.images.isNotEmpty)...[const SizedBox(height:10),Text('UNSORTED ITEMS  ·  '+b.images.length.toString(),style:TextStyle(color:ink.withOpacity(.68),fontSize:10,fontWeight:FontWeight.w800,letterSpacing:.8)),const SizedBox(height:7),DragTarget<String>(onWillAcceptWithDetails:(_)=>true,onAcceptWithDetails:(d)async{for(final t in b.tiers){t.items.remove(d.data);}if(!b.images.contains(d.data))b.images.add(d.data);await widget.onChanged();if(mounted)setState((){});},builder:(ctx,candidates,_)=>Container(padding:const EdgeInsets.all(5),decoration:BoxDecoration(borderRadius:BorderRadius.circular(12),border:candidates.isEmpty?null:Border.all(color:accent,width:2)),child:Wrap(spacing:5,runSpacing:6,children:b.images.map((p)=>DraggableThumb(path:p,dark:dark,showTitle:widget.store.titles,onRemove:()async{b.images.remove(p);await widget.onChanged();if(mounted)setState((){});})).toList())))],
  ]))),
  Padding(padding:const EdgeInsets.fromLTRB(14,6,14,10),child:Glass(dark:dark,padding:const EdgeInsets.all(6),radius:25,child:Row(children:[Expanded(child:Pill(text:'Tiers',icon:Icons.tune,onTap:widget.onEdit,dark:dark,subtle:true)),const SizedBox(width:7),Expanded(flex:2,child:Primary(text:'+  Add items',dark:dark,onTap:widget.onPick))]))),
 ]);
 String _month(int m)=>const ['Jan','Feb','Mar','Apr','May','Jun','Jul','Aug','Sep','Oct','Nov','Dec'][m-1];
}
class DraggableThumb extends StatelessWidget{
 const DraggableThumb({required this.path,required this.dark,required this.showTitle,required this.onRemove});final String path;final bool dark,showTitle;final VoidCallback onRemove;
 @override Widget build(BuildContext context){
  final thumb=Thumb(path:path,width:37,height:46,title:showTitle?path.split(Platform.pathSeparator).last:null);
  return LongPressDraggable<String>(data:path,dragAnchorStrategy:pointerDragAnchorStrategy,feedback:Material(color:Colors.transparent,elevation:10,child:Thumb(path:path,width:57,height:70)),childWhenDragging:Opacity(opacity:.28,child:thumb),child:Stack(clipBehavior:Clip.none,children:[thumb,Positioned(right:-4,top:-5,child:PopupMenuButton<String>(padding:EdgeInsets.zero,iconSize:13,icon:Icon(Icons.more_horiz,color:dark?Colors.white70:Colors.black54),onSelected:(_)=>onRemove(),itemBuilder:(_)=>const[PopupMenuItem(value:'remove',child:Text('Remove'))]))]));
 }
}
class Thumb extends StatelessWidget{
 const Thumb({required this.path,required this.width,required this.height,this.title});final String path;final double width,height;final String? title;
 @override Widget build(BuildContext context){final f=File(path);return Column(mainAxisSize:MainAxisSize.min,children:[ClipRRect(borderRadius:BorderRadius.circular(7),child:SizedBox(width:width,height:height,child:f.existsSync()?Image.file(f,fit:BoxFit.cover,errorBuilder:(_,__,___)=>const Icon(Icons.broken_image)):const Icon(Icons.image))),if(title!=null)SizedBox(width:width,child:Text(title!,maxLines:1,overflow:TextOverflow.ellipsis,style:const TextStyle(fontSize:7)))]);}
}

class TierManager extends StatefulWidget{const TierManager({required this.board,required this.dark,required this.onChanged});final Board board;final bool dark;final Future<void> Function() onChanged;@override State<TierManager> createState()=>_TierManagerState();}
class _TierManagerState extends State<TierManager>{
 Color get ink=>widget.dark?Colors.white:const Color(0xFF29233B);
 Future<void> edit([int? index])async{final c=TextEditingController(text:index==null?'':widget.board.tiers[index].name);Color color=index==null?tierColors[widget.board.tiers.length%tierColors.length]:widget.board.tiers[index].color;
 final v=await showDialog<(String,Color)>(context:context,builder:(ctx)=>StatefulBuilder(builder:(ctx,setD)=>GlassDialog(title:index==null?'New tier':'Rename tier',dark:widget.dark,child:Column(mainAxisSize:MainAxisSize.min,children:[TextField(controller:c,style:TextStyle(color:ink),decoration:const InputDecoration(hintText:'Tier name')),const SizedBox(height:12),Wrap(spacing:9,children:tierColors.map((x)=>GestureDetector(onTap:()=>setD(()=>color=x),child:Container(width:27,height:27,decoration:BoxDecoration(color:x,borderRadius:BorderRadius.circular(8),border:Border.all(color:x==color?ink:Colors.transparent,width:2))))).toList())]),actions:[DialogAction(text:'Cancel',onTap:()=>Navigator.pop(ctx)),DialogAction(text:'Save',primary:true,onTap:()=>c.text.trim().isNotEmpty?Navigator.pop(ctx,(c.text.trim(),color)):null)])));
 if(v!=null){setState((){if(index==null)widget.board.tiers.add(Tier(v.$1,v.$2));else{widget.board.tiers[index].name=v.$1;widget.board.tiers[index].color=v.$2;}});await widget.onChanged();}
 }
 Future<void> remove(int i)async{final t=widget.board.tiers.removeAt(i);widget.board.images.addAll(t.items);setState((){});await widget.onChanged();}
 @override Widget build(BuildContext context)=>SafeArea(child:Padding(padding:EdgeInsets.fromLTRB(17,12,17,MediaQuery.viewInsetsOf(context).bottom+17),child:Glass(dark:widget.dark,child:Column(mainAxisSize:MainAxisSize.min,children:[
  Container(width:38,height:4,decoration:BoxDecoration(color:ink.withOpacity(.3),borderRadius:BorderRadius.circular(5))),const SizedBox(height:14),
  Row(children:[Text('Edit tiers',style:TextStyle(color:ink,fontSize:20,fontWeight:FontWeight.w900)),const Spacer(),IconButton(onPressed:()=>edit(),icon:const Icon(Icons.add_circle_outline,color:accent))]),
  ConstrainedBox(constraints:const BoxConstraints(maxHeight:370),child:ReorderableListView(shrinkWrap:true,onReorder:(a,b){setState((){if(b>a)b--;final t=widget.board.tiers.removeAt(a);widget.board.tiers.insert(b,t);});widget.onChanged();},children:widget.board.tiers.indexed.map((e)=>ListTile(key:ValueKey(e.$1.toString()+e.$2.name),contentPadding:EdgeInsets.zero,leading:CircleAvatar(radius:13,backgroundColor:e.$2.color),title:Text(e.$2.name,style:TextStyle(color:ink)),trailing:Row(mainAxisSize:MainAxisSize.min,children:[IconButton(onPressed:()=>edit(e.$1),icon:Icon(Icons.edit_outlined,color:ink)),IconButton(onPressed:()=>remove(e.$1),icon:const Icon(Icons.delete_outline,color:Colors.redAccent)),const Icon(Icons.drag_handle,color:Colors.grey)]))).toList())),
  const SizedBox(height:8),Primary(text:'Done',dark:widget.dark,onTap:()=>Navigator.pop(context)),
 ]))));
}

class Settings extends StatelessWidget{
 const Settings({super.key,required this.store,required this.onBack});final Store store;final VoidCallback onBack;
 @override Widget build(BuildContext context){final d=store.dark;final ink=d?Colors.white:const Color(0xFF29233B);final muted=d?const Color(0xFFB9B0CB):const Color(0xFF777087);
 Widget group(String title,List<Widget> children)=>Padding(padding:const EdgeInsets.only(bottom:18),child:Column(crossAxisAlignment:CrossAxisAlignment.start,children:[Padding(padding:const EdgeInsets.only(left:12,bottom:8),child:Text(title,style:TextStyle(color:muted,fontSize:12,fontWeight:FontWeight.bold))),Glass(dark:d,padding:const EdgeInsets.symmetric(horizontal:14,vertical:3),child:Column(children:children.indexed.map((e)=>Column(children:[e.$2,if(e.$1<children.length-1)Divider(height:1,color:ink.withOpacity(.08))])).toList()))]));
 Widget value(String title,String v,VoidCallback tap)=>SizedBox(height:54,child:InkWell(onTap:tap,child:Row(children:[Expanded(child:Text(title,style:TextStyle(color:ink,fontSize:14))),Text(v,style:TextStyle(color:muted,fontSize:12))])));
 Widget toggle(String title,bool v,ValueChanged<bool> change)=>SizedBox(height:54,child:Row(children:[Expanded(child:Text(title,style:TextStyle(color:ink,fontSize:14))),Switch.adaptive(value:v,onChanged:change,activeColor:accent)]));
 return ListView(padding:const EdgeInsets.fromLTRB(21,20,21,28),children:[
  CircleAction(icon:Icons.chevron_left,dark:d,onTap:onBack,size:42),const SizedBox(height:22),Text('Settings',style:TextStyle(color:ink,fontSize:29,fontWeight:FontWeight.w900)),Text('Tierly',style:TextStyle(color:muted,fontSize:13)),const SizedBox(height:24),
  group('Appearance',[value('Theme',d?'Dark':'Light',()=>store.set('dark',!d)),value('Language',store.language,()=>store.set('language',store.language=='English'?'Русский':'English')),toggle('Show item titles',store.titles,(v)=>store.set('titles',v)),toggle('Haptics',store.haptics,(v)=>store.set('haptics',v))]),
  group('Data',[value('Back up boards','›',()async{final dir=await getTemporaryDirectory();final f=File(dir.path+'/TIERLY_backup.json');await f.writeAsString(jsonEncode(store.boards.map((e)=>e.json()).toList()));await Share.shareXFiles([XFile(f.path)]);}),value('Restore backup','›',()=>ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content:Text('Restore will be added in a later update.'))),),value('Export quality','High',()=>{})]),
  group('About',[value('Send feedback','›',()=>{}),value('Privacy policy','›',()=>showDialog(context:context,builder:(_)=>GlassDialog(title:'Privacy',dark:d,child:Text('Your boards and images are stored locally on this device.',style:TextStyle(color:muted)),actions:[DialogAction(text:'OK',primary:true,onTap:()=>Navigator.pop(context))])))])
 ]);}
}

class Aurora extends StatefulWidget{const Aurora({super.key});@override State<Aurora> createState()=>_AuroraState();}
class _AuroraState extends State<Aurora> with SingleTickerProviderStateMixin{
 ui.FragmentProgram? program;late final controller=AnimationController(vsync:this,duration:const Duration(seconds:24))..repeat();
 @override void initState(){super.initState();ui.FragmentProgram.fromAsset('shaders/aurora.frag').then((p){if(mounted)setState(()=>program=p);}).catchError((_){ });}
 @override void dispose(){controller.dispose();super.dispose();}
 @override Widget build(BuildContext context)=>AnimatedBuilder(animation:controller,builder:(_,__)=>CustomPaint(painter:AuroraPainter(program,controller.value,Theme.of(context).brightness==Brightness.dark),child:const SizedBox.expand()));
}
class AuroraPainter extends CustomPainter{
 AuroraPainter(this.program,this.time,this.dark);final ui.FragmentProgram? program;final double time;final bool dark;
 @override void paint(Canvas canvas,Size size){final rect=Offset.zero&size;canvas.drawColor(dark?const Color(0xFF0A0912):const Color(0xFFF5F1FC),BlendMode.src);
 if(program!=null){final sh=program!.fragmentShader();sh.setFloat(0,size.width);sh.setFloat(1,size.height);sh.setFloat(2,time*6.28318);sh.setFloat(3,dark?1:0);canvas.drawRect(rect,Paint()..shader=sh);sh.dispose();}
 else{final cs=dark?[const Color(0xFF342454),const Color(0xFF173944),const Color(0xFF3B2141)]:[const Color(0xFFE5D9FF),const Color(0xFFD8E9E8),const Color(0xFFF8E3EE)];for(var i=0;i<3;i++){final c=Offset(size.width*(.16+i*.36+.06*(time-.5)),size.height*(.2+i%2*.5));canvas.drawCircle(c,size.width*.68,Paint()..shader=ui.Gradient.radial(c,size.width*.68,[cs[i].withOpacity(.6),cs[i].withOpacity(0)]));}}
 }
 @override bool shouldRepaint(covariant AuroraPainter old)=>old.time!=time||old.dark!=dark||old.program!=program;
}
class Glass extends StatelessWidget{
 const Glass({required this.dark,required this.child,this.padding=const EdgeInsets.all(15),this.radius=22});final bool dark;final Widget child;final EdgeInsets padding;final double radius;
 @override
 Widget build(BuildContext context) => ClipRRect(
   borderRadius: BorderRadius.circular(radius),
   child: BackdropFilter(
     filter: ui.ImageFilter.blur(sigmaX: 24, sigmaY: 24),
     child: Container(
       padding: padding,
       decoration: BoxDecoration(
         color: (dark ? const Color(0xFF343047) : Colors.white).withOpacity(dark ? .36 : .58),
         borderRadius: BorderRadius.circular(radius),
         border: Border.all(color: (dark ? Colors.white : const Color(0xFF7C6A9E)).withOpacity(.16)),
         gradient: LinearGradient(
           begin: Alignment.topLeft, end: Alignment.bottomRight,
           colors: [Colors.white.withOpacity(dark ? .10 : .48), Colors.white.withOpacity(.025)],
         ),
         boxShadow: [BoxShadow(color: Colors.black.withOpacity(dark ? .13 : .04), blurRadius: 22, offset: const Offset(0, 9))],
       ),
       child: child,
     ),
   ),
 );
}
class Primary extends StatelessWidget{const Primary({required this.text,required this.dark,required this.onTap,this.height=49});final String text;final bool dark;final VoidCallback onTap;final double height;@override Widget build(BuildContext context)=>Material(color:Colors.transparent,child:InkWell(onTap:onTap,borderRadius:BorderRadius.circular(28),child:Ink(height:height,decoration:BoxDecoration(borderRadius:BorderRadius.circular(28),gradient:const LinearGradient(colors:[Color(0xFFB79AFF),Color(0xFF8F6BFA),Color(0xFF795CE8)]),boxShadow:[BoxShadow(color:accent.withOpacity(.3),blurRadius:17,offset:const Offset(0,6))]),child:Center(child:Text(text,style:const TextStyle(color:Color(0xFF211936),fontWeight:FontWeight.w900,fontSize:14))))));}
class Pill extends StatelessWidget{const Pill({required this.text,required this.icon,required this.onTap,required this.dark,this.subtle=false,this.compact=false});final String text;final IconData icon;final VoidCallback onTap;final bool dark,subtle,compact;@override Widget build(BuildContext context)=>Material(color:Colors.transparent,child:InkWell(onTap:onTap,borderRadius:BorderRadius.circular(24),child:Container(height:compact?38:47,padding:const EdgeInsets.symmetric(horizontal:12),decoration:BoxDecoration(borderRadius:BorderRadius.circular(24),color:subtle?(dark?Colors.white.withOpacity(.08):Colors.white.withOpacity(.6)):accent),child:Row(mainAxisAlignment:MainAxisAlignment.center,children:[Icon(icon,size:16,color:subtle?(dark?Colors.white:const Color(0xFF302743)):const Color(0xFF211936)),const SizedBox(width:6),Text(text,style:TextStyle(color:subtle?(dark?Colors.white:const Color(0xFF302743)):const Color(0xFF211936),fontSize:12,fontWeight:FontWeight.w800))]))));}
class CircleAction extends StatelessWidget{const CircleAction({required this.icon,required this.dark,required this.onTap,this.size=46});final IconData icon;final bool dark;final VoidCallback onTap;final double size;@override Widget build(BuildContext context)=>Glass(dark:dark,padding:EdgeInsets.zero,radius:size/2,child:SizedBox(width:size,height:size,child:IconButton(onPressed:onTap,icon:Icon(icon,color:dark?Colors.white:const Color(0xFF302743)))));}
class GlassDialog extends StatelessWidget{const GlassDialog({required this.title,required this.dark,required this.child,required this.actions});final String title;final bool dark;final Widget child;final List<Widget> actions;@override Widget build(BuildContext context)=>Dialog(backgroundColor:Colors.transparent,insetPadding:const EdgeInsets.symmetric(horizontal:26),child:Glass(dark:dark,radius:25,child:Column(mainAxisSize:MainAxisSize.min,crossAxisAlignment:CrossAxisAlignment.start,children:[Text(title,style:TextStyle(color:dark?Colors.white:const Color(0xFF29233B),fontSize:19,fontWeight:FontWeight.w900)),const SizedBox(height:14),child,const SizedBox(height:17),Row(children:actions.map((a)=>Expanded(child:Padding(padding:const EdgeInsets.symmetric(horizontal:3),child:a))).toList())])));}
class DialogAction extends StatelessWidget{const DialogAction({required this.text,required this.onTap,this.primary=false});final String text;final VoidCallback onTap;final bool primary;@override Widget build(BuildContext context)=>TextButton(onPressed:onTap,style:TextButton.styleFrom(backgroundColor:primary?accent:Colors.white.withOpacity(.07),foregroundColor:primary?const Color(0xFF211936):Colors.white,padding:const EdgeInsets.symmetric(vertical:12),shape:RoundedRectangleBorder(borderRadius:BorderRadius.circular(22))),child:Text(text,style:const TextStyle(fontWeight:FontWeight.w800,fontSize:12)));}
class ChoiceTile extends StatelessWidget {
 const ChoiceTile({required this.text, required this.selected, required this.onTap});
 final String text;
 final bool selected;
 final VoidCallback onTap;
 @override
 Widget build(BuildContext context) {
   return Padding(
     padding: const EdgeInsets.only(top: 5),
     child: InkWell(
       onTap: onTap,
       borderRadius: BorderRadius.circular(12),
       child: Container(
         width: double.infinity,
         padding: const EdgeInsets.all(11),
         decoration: BoxDecoration(
           borderRadius: BorderRadius.circular(12),
           color: selected ? accent.withOpacity(.2) : Colors.white.withOpacity(.05),
           border: Border.all(color: selected ? accent.withOpacity(.55) : Colors.white.withOpacity(.08)),
         ),
         child: Text(
           (selected ? '●  ' : '○  ') + text,
           style: TextStyle(
             color: Theme.of(context).brightness == Brightness.dark ? Colors.white : const Color(0xFF29233B),
             fontSize: 12, fontWeight: FontWeight.w700,
           ),
         ),
       ),
     ),
   );
 }
}

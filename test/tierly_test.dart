import 'package:flutter_test/flutter_test.dart';
import 'package:tierly/main.dart';
void main(){
 test('legacy board JSON is decoded',(){
  final b=Board.parse({'id':'old','title':'My list','images':['a.jpg'],'rows':[{'name':'S','color':4294942827,'items':['b.jpg']}]});
  expect(b.title,'My list');expect(b.images,['a.jpg']);expect(b.tiers.single.items,['b.jpg']);
 });
}

package app.price.bell;
import java.nio.file.*;
class Test{
 public static void main(String[] args)throws Exception{
 int count=0;
 for(String line:Files.readAllLines(Paths.get(args[0]))){
 String s=line.substring(2,line.indexOf("=")); Quote q=new Quote(s,line,0);
 String t=q.price.toString();
 assert q.hit("买入",t)&&q.hit("卖出",t);
 assert !q.hit("买入","0")&&q.hit("卖出","0");
 assert q.hit("买入","999999")&&!q.hit("卖出","999999");
 long stamp=-q.age;
 assert new Quote(s,line,stamp+120).fresh(false);
 assert !new Quote(s,line,stamp+121).fresh(false);
 assert new Quote(s,line,stamp+1200).fresh(true);
 assert !new Quote(s,line,stamp+1201).fresh(true);
 System.out.println(q.label+" PASS");count++;
 }assert count>=4;
 }}

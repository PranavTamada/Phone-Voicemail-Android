package app.iris.core.audio.trial;
public final class RulesTest{
 static int checks;
 static void ok(boolean t){if(!t)throw new AssertionError("case "+(checks+1));checks++;}
 static Gate ready(){
     Gate g=new Gate(new Object(),true);
     g.update(true,true,"A","7-80","sim",true);g.stabilize(g.revision);
     return g;
 }
 public static void main(String[] argv){
     Gate g=ready();long t=g.revision;
     ok(!g.begin(new Object(),t));
     ok(!g.begin(g.owner,t-1));
     ok(g.begin(g.owner,t));
     ok(g.checking&&g.used);
     ok(!g.begin(g.owner,t));
     g.finish();ok(!g.checking&&g.used);
     ok(!g.begin(g.owner,t));
     g=new Gate(new Object(),false);ok(!g.begin(g.owner,g.revision));
     for(int i=0;i<7;i++){
        g=ready();t=g.revision;ok(g.begin(g.owner,t));
        if(i==6)g.block("second caller");
        else g.update(i!=0,i!=1,i==2?"B":"A",i==3?"7-81":"7-80",i==4?"sim2":"sim",i!=5);
        ok(g.barrier!=null);ok(g.revision!=t);
        g.finish();
        g.update(true,true,"A","7-80","sim",true);g.stabilize(g.revision);
        ok(!g.begin(g.owner,g.revision));
     }
     g=ready();g.update(true,false,"A","7-80","sim",true);g.stabilize(g.revision);
     ok(!g.begin(g.owner,g.revision));
     g=ready();t=g.revision;g.update(true,true,"B","7-81","sim",true);
     ok(!g.begin(g.owner,t));ok(!g.begin(g.owner,g.revision));
     g.stabilize(g.revision);ok(!g.begin(g.owner,t));ok(g.begin(g.owner,g.revision));
     g=ready();g.update(true,true,"A","7-80","sim",false);g.stabilize(g.revision);
     ok(!g.begin(g.owner,g.revision));
     g=ready();t=g.revision;
     g.update(true,true,"A","7-81","sim",true);
     ok(!g.stabilize(t));ok(g.stabilize(g.revision));
     g.update(true,true,"A","","sim",true);
     ok(!g.begin(g.owner,g.revision));
     System.out.println(checks+" policy assertions passed");
 }
}

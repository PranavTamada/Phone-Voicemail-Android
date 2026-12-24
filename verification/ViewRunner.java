package app.iris;

import java.util.*;
import org.junit.Test;
import org.junit.runner.*;
import org.junit.runner.manipulation.Filter;
import org.junit.runner.notification.Failure;

/** Runs a part of a view suite, such as 2/3, or the tests named by the second argument. */
public final class ViewRunner {
    public static void main(String[] args)throws Exception{
        Class<?> suite=Class.forName(args[0]);
        List<String> names=new ArrayList<>();
        for(java.lang.reflect.Method m:suite.getMethods())if(m.isAnnotationPresent(Test.class))names.add(m.getName());
        Collections.sort(names);
        Set<String> mine=new HashSet<>();
        if(args[1].matches("\\d+/\\d+")){
            int part=Integer.parseInt(args[1].split("/")[0]),of=Integer.parseInt(args[1].split("/")[1]);
            for(int i=0;i<names.size();i++)if(i%of==part-1)mine.add(names.get(i));
        }else for(String name:args[1].split(","))if(names.contains(name))mine.add(name);else throw new IllegalArgumentException("No test "+name);
        JUnitCore junit=new JUnitCore();
        Map<String,Long> took=new TreeMap<>();
        junit.addListener(new org.junit.runner.notification.RunListener(){
            long began;
            @Override public void testStarted(Description d){began=System.currentTimeMillis();}
            @Override public void testFinished(Description d){took.merge(d.getMethodName().replaceAll("\\[.*",""),System.currentTimeMillis()-began,Long::sum);}
        });
        Result result=junit.run(Request.aClass(suite).filterWith(new Filter(){
            @Override public boolean shouldRun(Description d){
                if(d.isTest())return mine.contains(d.getMethodName().replaceAll("\\[.*",""));
                for(Description child:d.getChildren())if(shouldRun(child))return true;
                return false;
            }
            @Override public String describe(){return args[1];}
        }));
        took.entrySet().stream().sorted((a,b)->Long.compare(b.getValue(),a.getValue())).limit(3)
            .forEach(e->System.out.println("slow "+e.getKey()+" "+e.getValue()+" ms"));
        for(Failure f:result.getFailures())System.out.println("FAIL "+f.getDescription()+"\n"+f.getTrace());
        if(result.getFailureCount()>0 || result.getRunCount()==0 || result.getRunCount()%mine.size()!=0){
            System.out.println("Ran "+result.getRunCount()+" of "+mine.size()+", "+result.getFailureCount()+" failed");
            System.exit(1);
        }
        System.out.println("OK "+result.getRunCount()+" runs of "+mine.size()+" from "+names.size()+" tests");
        System.exit(0);
    }
}

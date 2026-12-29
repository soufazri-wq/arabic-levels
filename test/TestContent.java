package com.djlal.arabiclevels;
public class TestContent {
    static void check(boolean c, String m){ if(!c) throw new AssertionError(m); }
    public static void main(String[] a){
        check(Content.LEVELS.length==4,"levels!=4");
        int lessons=0, qs=0;
        for(Content.Level lv: Content.LEVELS){
            check(lv.lessons.length>=4,"lessons<4 "+lv.title);
            check(lv.test.length>=8,"test<8 "+lv.title);
            for(Content.Lesson ls: lv.lessons){
                lessons++;
                check(ls.rule.length()>80,"rule short "+ls.title);
                check(ls.examples.length>=3,"examples<3 "+ls.title);
                for(String[] e: ls.examples) check(e[0].contains(e[1]),"highlight missing: "+ls.title+" / "+e[1]);
                int dict=0;
                for(Content.Q q: ls.qs){ qs++; if(q.dict!=null) dict++; else {
                    check(q.opts.length==4,"opts!=4 "+q.q);
                    check(q.correct>=0&&q.correct<4,"correct range "+q.q);
                } check(q.why.length()>10,"why short "+q.q); }
                check(dict==1,"dict!=1 "+ls.title+" ="+dict);
            }
            for(Content.Q q: lv.test){ qs++; check(q.dict==null,"test dict"); check(q.correct>=0&&q.correct<4,"test correct"); }
        }
        // تطبيع الإملاء
        check(MainActivity.normalize("كَتَبَ الطَّالِبُ الدَّرْسَ.").equals("كتب الطالب الدرس"),"normalize diacritics");
        check(!MainActivity.normalize("المدرسة").equals(MainActivity.normalize("المدرسه")),"ta marbuta must differ");
        check(!MainActivity.normalize("أحسن").equals(MainActivity.normalize("احسن")),"hamza must differ");
        check(Texts.TEXTS.length==50,"texts!=50");
        java.util.Set<String> titles=new java.util.HashSet<>();
        for(String[] t: Texts.TEXTS){ check(t.length==3,"text fields"); check(titles.add(t[0]),"dup title "+t[0]); check(t[2].length()>200,"text short "+t[0]); }
        System.out.println("OK levels=4 lessons="+lessons+" questions="+qs+" texts=50");
    }
}

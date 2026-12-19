import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import app.tuxguitar.song.factory.TGFactory;
import app.tuxguitar.song.models.*;
import app.tuxguitar.song.models.effects.*;
import app.tuxguitar.io.base.*;

public class BuildTab {
  static TGFactory f = new TGFactory();
  static TGDuration duration(String s) {
    Matcher m=Pattern.compile("([whqesxz])(\\.{0,2})(t|\\{(\\d+):(\\d+)\\})?").matcher(s);
    if(!m.matches())throw new IllegalArgumentException("Invalid duration: "+s);
    TGDuration d=f.newDuration();
    d.setValue(new int[]{1,2,4,8,16,32,64}["whqesxz".indexOf(s.charAt(0))]);
    d.setDotted(s.contains(".")&&!s.contains("..")); d.setDoubleDotted(s.contains(".."));
    if(s.contains("t")){d.getDivision().setEnters(3);d.getDivision().setTimes(2);}
    else if(m.group(4)!=null){
      int enters=Integer.parseInt(m.group(4)),times=Integer.parseInt(m.group(5));
      boolean supported=false;
      for(TGDivisionType dt:TGDivisionType.DIVISION_TYPES)if(dt.getEnters()==enters&&dt.getTimes()==times)supported=true;
      if(!supported)throw new IllegalArgumentException("Unsupported tuplet: "+s);
      d.getDivision().setEnters(enters);d.getDivision().setTimes(times);
    }
    return d;
  }
  static void bend(TGNoteEffect ef,int... values) {
    TGEffectBend b=f.newEffectBend();
    // TuxGuitar bend values are quarter-tone steps: full tone = 4.
    for(int i=0;i<values.length;i+=2)b.addPoint(values[i],2*values[i+1]);
    ef.setBend(b);
  }
  static void effects(TGNote n,String text,TGBeat beat) {
    TGNoteEffect e=n.getEffect();
    for(String x:text.split(",")){
      switch(x){
        case "v":e.setVibrato(true);break;
        case "ha":e.setHammer(true);break;
        case "sl":e.setSlide(true);break;
        case "b1":bend(e,0,0,6,1,12,1);break;
        case "b2":bend(e,0,0,6,2,12,2);break;
        case "br1":bend(e,0,0,4,1,7,1,12,0);break;
        case "br2":bend(e,0,0,4,2,7,2,12,0);break;
        case "pr2":bend(e,0,2,3,2,12,0);break;
        case "hold1":bend(e,0,1,12,1);break;
        case "hold2":bend(e,0,2,12,2);break;
        case "release1":bend(e,0,1,12,0);break;
        case "release2":bend(e,0,2,12,0);break;
        case "rise01":bend(e,0,0,12,1);break;
        case "rise12":bend(e,0,1,12,2);break;
        case "in":case "out":
          TGText t=f.newText();t.setValue(x.equals("in")?"slide in":"slide out");beat.setText(t);break;
        default:
          if(x.startsWith("g=")){
            String[] gspec=x.substring(2).split("/");if(gspec.length!=4)throw new IllegalArgumentException("Invalid grace: "+x);
            TGEffectGrace g=f.newEffectGrace();int fret=Integer.parseInt(gspec[0]),den=Integer.parseInt(gspec[1]);
            if(fret<0||fret>beat.getMeasure().getTrack().getMaxFret())throw new IllegalArgumentException("Invalid grace fret");
            g.setFret(fret);g.setDuration(den==16?3:den==32?2:den==64?1:0);
            if(g.getDuration()==0)throw new IllegalArgumentException("Grace denominator must be 16,32,64");
            String[] transitions={"none","slide","bend","hammer"};int transition=Arrays.asList(transitions).indexOf(gspec[2]);
            if(transition<0||!(gspec[3].equals("on")||gspec[3].equals("off")))throw new IllegalArgumentException("Invalid grace transition or placement");
            g.setTransition(transition);g.setOnBeat(gspec[3].equals("on"));e.setGrace(g);
          }else if(x.startsWith("curve=")){
            TGEffectBend b=f.newEffectBend();int previous=-1;
            for(String point:x.substring(6).split("_")){
              String[] pv=point.split("/");if(pv.length!=2)throw new IllegalArgumentException("Invalid bend point");
              int pos=Integer.parseInt(pv[0]);double value=Double.parseDouble(pv[1]);
              if(pos<0||pos>12||pos<=previous||!Double.isFinite(value)||value<0||value>6||value*2!=Math.rint(value*2))throw new IllegalArgumentException("Invalid bend position/amplitude");
              b.addPoint(pos,(int)Math.round(value*2));previous=pos;
            }
            if(b.getPoints().size()<2||b.getPoints().get(0).getPosition()!=0||previous!=12)throw new IllegalArgumentException("Bend must span positions 0 through 12");
            e.setBend(b);
          }else throw new IllegalArgumentException("Unknown effect "+x);
      }
    }
  }
  static String fingerprint(TGSong song) {
    StringBuilder s=new StringBuilder();
    s.append(song.getName()).append('|').append(song.getArtist()).append('|').append(song.getComments()).append('|');
    for(int i=0;i<song.countMeasureHeaders();i++){
      TGMeasureHeader h=song.getMeasureHeader(i);
      s.append(h.getNumber()).append(',').append(h.getStart()).append(',').append(h.getTempo().getQuarterValue()).append(';');
      s.append(h.getTimeSignature().getNumerator()).append('/').append(h.getTimeSignature().getDenominator().getValue());
      if(h.getMarker()!=null)s.append(h.getMarker().getTitle());
    }
    for(int ti=0;ti<song.countTracks();ti++){
      TGTrack t=song.getTrack(ti);
      for(TGString str:t.getStrings())s.append(str.getNumber()).append('/').append(str.getValue()).append(';');
      for(int mi=0;mi<t.countMeasures();mi++)for(TGBeat b:t.getMeasure(mi).getBeats()){
        s.append(b.getStart()).append(':');
        TGVoice v=b.getVoice(0); TGDuration d=v.getDuration();
        s.append(d.getValue()).append('/').append(d.isDotted()).append('/').append(d.isDoubleDotted()).append('/').append(d.getDivision().getEnters()).append('/').append(d.getDivision().getTimes());
        for(TGNote n:v.getNotes()){
          TGNoteEffect e=n.getEffect();
          s.append('[').append(n.getString()).append('/').append(n.getValue()).append('/').append(n.isTiedNote()).append('/').append(e.isVibrato()).append('/').append(e.isHammer()).append('/').append(e.isSlide());
          if(e.isBend())for(TGEffectBend.BendPoint p:e.getBend().getPoints())s.append('/').append(p.getPosition()).append('=').append(p.getValue());
          if(e.isGrace()){TGEffectGrace g=e.getGrace();s.append("grace").append(g.getFret()).append('/').append(g.getDuration()).append('/').append(g.getTransition()).append('/').append(g.isOnBeat()).append('/').append(g.isDead()).append('/').append(g.getDynamic());}
          s.append(']');
        }
        if(b.getText()!=null)s.append(b.getText().getValue());
      }
    }
    return s.toString();
  }
  static String required(Properties p,String key){
    String value=p.getProperty(key);if(value==null||value.trim().isEmpty())throw new IllegalArgumentException("Missing property: "+key);return value.trim();
  }
  static int[] meter(String value){
    if(!value.matches("[1-9][0-9]*/(1|2|4|8|16|32|64)"))throw new IllegalArgumentException("Invalid meter: "+value);
    String[] parts=value.split("/");return new int[]{Integer.parseInt(parts[0]),Integer.parseInt(parts[1])};
  }
  public static void main(String[] args)throws Exception {
    if(args.length<3||args.length>4)throw new IllegalArgumentException("Usage: BuildTab input.txt song.properties output.tg [preview.pdf]");
    Properties props=new Properties();String config=Files.readString(Paths.get(args[1]),StandardCharsets.UTF_8);if(config.startsWith("\uFEFF"))config=config.substring(1);props.load(new StringReader(config));
    TGSong song=f.newSong();song.setName(required(props,"title"));song.setArtist(props.getProperty("artist",""));song.setComments(props.getProperty("comments",""));
    int program=Integer.parseInt(props.getProperty("program","25"));if(program<0||program>127)throw new IllegalArgumentException("Invalid program");
    TGChannel ch=f.newChannel();ch.setChannelId(0);ch.setName("Guitar");ch.setProgram((short)program);song.addChannel(ch);
    TGTrack track=f.newTrack();track.setNumber(1);track.setName(props.getProperty("track","Guitar"));track.setChannelId(0);track.setMaxFret(Integer.parseInt(props.getProperty("maxFret","36")));
    if(track.getMaxFret()<0||track.getMaxFret()>127)throw new IllegalArgumentException("Invalid maxFret");
    String[] tuning=required(props,"tuning").split(",");if(tuning.length<1||tuning.length>7)throw new IllegalArgumentException("Supported string count: 1-7");
    for(int i=0;i<tuning.length;i++){int pitch=Integer.parseInt(tuning[i].trim());if(pitch<0||pitch>127)throw new IllegalArgumentException("Invalid tuning pitch");TGString st=f.newString();st.setNumber(i+1);st.setValue(pitch);track.getStrings().add(st);}song.addTrack(track);
    long start=TGDuration.getPreciseStartingPoint();int tempo=Integer.parseInt(required(props,"tempo"));int[] signature=meter(required(props,"meter"));int measureIndex=0,notes=0,ties=0,lastOriginal=-1;
    int[] previous=new int[tuning.length+1];Arrays.fill(previous,-1);StringBuilder audit=new StringBuilder("original_bar\tfile_bar\tticks\ttempo\tmeter\n");
    for(String line:Files.readAllLines(Paths.get(args[0]),StandardCharsets.UTF_8)){
      if(line.startsWith("\uFEFF"))line=line.substring(1);
      line=line.trim();if(line.isEmpty()||line.startsWith("#"))continue;
      String[] fields=line.split("\\|",2);if(fields.length!=2)throw new IllegalArgumentException("Missing |: "+line);
      String[] head=fields[0].trim().split("\\s+");int original=Integer.parseInt(head[0]);if(original<=lastOriginal)throw new IllegalArgumentException("Original bar numbers must increase");
      for(int i=1;i<head.length;i++){if(head[i].startsWith("tempo="))tempo=Integer.parseInt(head[i].substring(6));else if(head[i].startsWith("meter="))signature=meter(head[i].substring(6));else throw new IllegalArgumentException("Unknown measure setting: "+head[i]);}
      if(tempo<1||tempo>999)throw new IllegalArgumentException("Invalid tempo");
      TGMeasureHeader h=f.newHeader();h.setNumber(++measureIndex);h.setPreciseStart(start);h.getTempo().setQuarterValue(tempo);h.getTimeSignature().setNumerator(signature[0]);h.getTimeSignature().getDenominator().setValue(signature[1]);
      if(measureIndex==1||original!=lastOriginal+1){TGMarker m=f.newMarker();m.setTitle("Original bar "+original);h.setMarker(m);Arrays.fill(previous,-1);}lastOriginal=original;
      song.addMeasureHeader(h);TGMeasure measure=f.newMeasure(h);track.addMeasure(measure);long elapsed=0;
      for(String token:fields[1].trim().split("\\s+")){
        int colon=token.indexOf(':',token.indexOf('}')+1);if(colon<0)throw new IllegalArgumentException("Missing duration: "+token);
        String[] pair={token.substring(0,colon),token.substring(colon+1)};TGDuration d=duration(pair[0]);TGBeat beat=f.newBeat();beat.setPreciseStart(start+elapsed);TGVoice voice=beat.getVoice(0);voice.setEmpty(false);voice.setDuration(d);measure.addBeat(beat);
        int[] next=new int[previous.length];Arrays.fill(next,-1);
        if(!pair[1].equals("r"))for(String nt:pair[1].split("\\+")){
          String[] ne=nt.split("!",2);String p=ne[0];boolean tied=p.startsWith("~");if(tied)p=p.substring(1);
          String[] sf=p.split("/",-1);if(sf.length!=2)throw new IllegalArgumentException("Invalid pitch: "+p);int string=Integer.parseInt(sf[0]),fret=Integer.parseInt(sf[1]);
          if(string<1||string>tuning.length||fret<0||fret>track.getMaxFret())throw new IllegalArgumentException("Invalid string/fret at original "+original+": "+token);
          if(next[string]!=-1)throw new IllegalArgumentException("Duplicate string in chord at original "+original);
          if(tied&&previous[string]!=fret)throw new IllegalStateException("Invalid tie at original "+original+": "+token+" previous="+previous[string]);
          TGNote note=f.newNote();note.setString(string);note.setValue(fret);note.setTiedNote(tied);voice.addNote(note);notes++;if(tied)ties++;next[string]=fret;
          if(ne.length>1)effects(note,ne[1],beat);
        }
        previous=next;elapsed+=d.getPreciseTime();
      }
      long expected=h.getPreciseLength();if(elapsed!=expected)throw new IllegalStateException("Original bar "+original+" duration mismatch: "+TGDuration.toTime(elapsed)+" ticks, expected "+TGDuration.toTime(expected));
      audit.append(original).append('\t').append(measureIndex).append('\t').append(TGDuration.toTime(elapsed)).append('\t').append(tempo).append('\t').append(signature[0]).append('/').append(signature[1]).append('\n');start+=expected;
    }
    if(measureIndex==0)throw new IllegalArgumentException("No measures");
    Path output=Paths.get(args[2]).toAbsolutePath();Files.createDirectories(output.getParent());Path temp=Files.createTempFile(output.getParent(),"tg-verify-",".tmp");
    TGSongReaderHandle rh=new TGSongReaderHandle();
    try{
    TGSongWriterHandle wh=new TGSongWriterHandle();wh.setFactory(f);wh.setSong(song);wh.setOutputStream(new FileOutputStream(temp.toFile()));new app.tuxguitar.io.tg.TGSongWriterImpl().write(wh);
    rh.setFactory(f);rh.setInputStream(new FileInputStream(temp.toFile()));new app.tuxguitar.io.tg.TGSongReaderImpl().read(rh);
    if(!fingerprint(song).equals(fingerprint(rh.getSong())))throw new IllegalStateException("Native round-trip differs");
    Files.move(temp,output,StandardCopyOption.REPLACE_EXISTING);
    }finally{Files.deleteIfExists(temp);}
    if(args.length==4){TGSongWriterHandle pdf=new TGSongWriterHandle();pdf.setFactory(f);pdf.setSong(rh.getSong());pdf.setContext(new TGSongStreamContext());
    app.tuxguitar.graphics.control.print.TGPrintSettings ps=new app.tuxguitar.graphics.control.print.TGPrintSettings(1,1,measureIndex,app.tuxguitar.graphics.control.TGLayout.DISPLAY_TABLATURE | app.tuxguitar.graphics.control.TGLayout.DISPLAY_MODE_BLACK_WHITE);
    pdf.getContext().setAttribute(app.tuxguitar.graphics.control.print.TGPrintSettings.ATTRIBUTE_PRINT_STYLES,ps);
    pdf.setOutputStream(new FileOutputStream(args[3]));new app.tuxguitar.io.pdf.PDFSongWriter(new app.tuxguitar.util.TGContext()).write(pdf);}
    Files.writeString(Paths.get(output+".audit.tsv"),audit,StandardCharsets.UTF_8);
    System.out.println("Native TG write/read verified: "+measureIndex+" measures, "+notes+" notes, "+ties+" tied continuations.");
  }
}

package app.seirama.tv;

import android.app.Activity;
import android.widget.EditText;
import android.view.inputmethod.EditorInfo;
import org.json.JSONObject;
import java.util.*;
import java.util.concurrent.Callable;

/** Remote-friendly region selector shared by onboarding and settings. No location permission required. */
final class LocationPicker {
    private final Activity host;
    private final Runnable changed;
    private final String[] codes={"","","",""},names={"","","",""};
    private String[] hints;
    private Runnable regionBack;
    private final Map<String,List<Regions>> cache=new LinkedHashMap<String,List<Regions>>(){
        @Override protected boolean removeEldestEntry(Map.Entry<String,List<Regions>> item){return size()>8;}
    };
    private LocationPicker(Activity host,Runnable changed){this.host=host;this.changed=changed;}
    static void open(Activity host,Runnable changed){new LocationPicker(host,changed).menu();}

    private void menu(){
        if(!alive())return;
        List<LocationChoice> history=SetupLocation.recent();
        List<String> items=new ArrayList<>(Arrays.asList(Ui.tr("Search for a city or region"),Ui.tr("Indonesia  ·  Select region"),Ui.tr("Choose country")));
        for(LocationChoice c:history)items.add(Ui.tr("Recent  ·  ")+c.label());
        SettingsPage menu=dialog().setTitle(Ui.tr("Location  ·  ")+SetupLocation.label())
            .setItems(items.toArray(new String[0]),(d,i)->{
                if(i==0)search("","",this::menu);
                else if(i==1)regions(SetupLocation.current(),this::menu,false);
                else if(i==2)countries();
                else preview(history.get(i-3),this::menu);
            }).setNegativeButton(Ui.tr("Cancel"),null);
        if(!history.isEmpty())menu.setNeutralButton(Ui.tr("Clear history"),(d,i)->ThemeDialogs.builder(host).setTitle(Ui.tr("Clear location history?"))
                .setMessage(Ui.tr("Your current location will stay selected.")).setPositiveButton(Ui.tr("Delete"),(a,b)->{SetupLocation.forget();menu();})
                .setNegativeButton(Ui.tr("Back"),(a,b)->menu()).setOnCancelListener(a->menu()).show());
        menu.show().getListView().requestFocus();
    }
    private void countries(){
        List<String> codes=new ArrayList<>(Arrays.asList(Locale.getISOCountries()));
        Map<String,String> display=new HashMap<>();
        for(String code:codes)display.put(code,LocationChoice.countryName(code));
        codes.sort(Comparator.comparing(display::get));
        codes.remove("ID");codes.remove("JP");codes.add(0,"JP");codes.add(0,"ID");
        String[] labels=new String[codes.size()];
        for(int i=0;i<labels.length;i++)labels[i]=display.get(codes.get(i));
        dialog().setTitle(Ui.tr("Choose country")).setItems(labels,(d,i)->{
            if("ID".equals(codes.get(i)))regions(SetupLocation.current(),this::countries,false);
            else search(codes.get(i),"",this::countries);
        }).setNegativeButton(Ui.tr("Back"),(d,i)->menu()).setOnCancelListener(d->menu()).show().getListView().requestFocus();
    }
    private void search(String country,String query,Runnable back){
        EditText entry=new EditText(host);
        entry.setSingleLine();entry.setHint(Ui.tr("City or area name"));entry.setText(query);entry.setSelection(query.length());
        entry.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        String title=country.isEmpty()?Ui.tr("Find location"):Ui.tr("Find city  ·  ")+LocationChoice.countryName(country);
        SettingsPage box=dialog().setTitle(title).setMessage(Ui.tr("The search name goes to Open-Meteo."))
            .setView(entry).setNegativeButton(Ui.tr("Back"),(d,i)->back.run()).setOnCancelListener(d->back.run())
            .setPositiveButton(Ui.tr("Search"),null).show();
        box.getButton(-1).setOnClickListener(v->{
            String text=entry.getText().toString().trim();
            if(text.length()<2 || text.length()>100){entry.setError(Ui.tr("Enter 2–100 characters"));return;}
            box.dismiss();lookup(country,text,back);
        });
        entry.setOnEditorActionListener((v,action,event)->{
            if(action!=EditorInfo.IME_ACTION_SEARCH && action!=EditorInfo.IME_ACTION_DONE)return false;
            box.getButton(-1).performClick();return true;
        });
        entry.requestFocus();
    }
    private void lookup(String country,String query,Runnable back){
        Runnable edit=()->search(country,query,back);
        fetch(Ui.tr("Searching for ")+query,()->{
            List<LocationChoice> choices=new ArrayList<>();
            for(String[] row:HomeData.findCity(query,country)){
                try{choices.add(new LocationChoice(row,""));}catch(IllegalArgumentException ignored){}
            }
            return ()->{
                if(choices.isEmpty()){
                    SettingsPage empty=dialog().setTitle(Ui.tr("Location not found")).setMessage(Ui.tr("Try a different name or a shorter spelling."))
                        .setPositiveButton(Ui.tr("launcher|Search again"),(d,i)->edit.run()).setNegativeButton(Ui.tr("Cancel"),null).setOnCancelListener(d->edit.run());
                    if(country.isEmpty())empty.setNeutralButton(Ui.tr("Regions in Indonesia"),(d,i)->regions(null,edit,false));
                    empty.show();return;
                }
                results(country,choices,edit);
            };
        },()->lookup(country,query,back),edit);
    }
    private void results(String country,List<LocationChoice> choices,Runnable edit){
        Map<String,List<LocationChoice>> groups=new TreeMap<>();
        if(!country.isEmpty())for(LocationChoice c:choices)
            groups.computeIfAbsent(c.province.isEmpty()?Ui.tr("More"):c.province,k->new ArrayList<>()).add(c);
        if(groups.size()<2){cities(choices,edit);return;}
        String[] areas=groups.keySet().toArray(new String[0]);
        dialog().setTitle("JP".equals(country)?Ui.tr("Choose prefecture"):Ui.tr("Choose region"))
            .setItems(areas,(d,i)->cities(groups.get(areas[i]),()->results(country,choices,edit)))
            .setNegativeButton(Ui.tr("Back"),(d,i)->edit.run()).setOnCancelListener(d->edit.run()).show().getListView().requestFocus();
    }
    private void cities(List<LocationChoice> choices,Runnable back){
        String[] labels=new String[choices.size()];
        for(int i=0;i<labels.length;i++){
            LocationChoice c=choices.get(i);
            labels[i]=c.name+(c.region().isEmpty()?"":"  ·  "+c.region());
        }
        dialog().setTitle(Ui.tr("Choose location")).setItems(labels,(d,i)->preview(choices.get(i),()->cities(choices,back)))
            .setNegativeButton(Ui.tr("Back"),(d,i)->back.run()).setOnCancelListener(d->back.run()).show().getListView().requestFocus();
    }
    private void regions(LocationChoice seed,Runnable back,boolean auto){
        Arrays.fill(codes,"");Arrays.fill(names,"");regionBack=back;
        hints=new String[]{"","","",""};
        if(seed!=null && "ID".equals(seed.country)){
            hints=new String[]{seed.province,seed.county,seed.district.isEmpty()?seed.name:seed.district,seed.name};
            if(!seed.code.isEmpty()){
                for(int i=0;i<4;i++)codes[i]=seed.code.substring(0,i==3?seed.code.length():2+3*i);
                System.arraycopy(hints,0,names,0,4);
                show(3,false);return;
            }
        }
        show(0,auto);
    }
    private boolean alive(){return !host.isFinishing() && !host.isDestroyed();}
    private SettingsPage dialog(){return SettingsPage.builder(host);}
    private void fetch(String title,Callable<Runnable> worker,Runnable retry,Runnable back){
        if(!alive())return;
        SettingsPage wait=dialog().setTitle(title).setMessage(Ui.tr("Loading…")).setNegativeButton(Ui.tr("Back"),(d,i)->back.run()).setOnCancelListener(d->back.run()).show();
        new Thread(()->{
            try{
                Runnable next=worker.call();
                host.runOnUiThread(()->{
                    if(!alive() || !wait.isShowing())return;
                    wait.dismiss();next.run();
                });
            }catch(Exception error){
                host.runOnUiThread(()->{
                    if(!alive() || !wait.isShowing())return;
                    wait.dismiss();
                    SettingsPage notice=dialog().setTitle(Ui.tr("Region unavailable"))
                        .setMessage(Ui.tr("Check the connection or try another region. Your previous selection is saved."))
                        .setPositiveButton(Ui.tr("Try again"),(d,i)->retry.run()).setNegativeButton(Ui.tr("Cancel"),null);
                    notice.setOnCancelListener(d->back.run()).setNeutralButton(Ui.tr("Back"),(d,i)->back.run());
                    notice.show();
                });
            }
        },"LocationLookup").start();
    }
    private void show(int level,boolean auto){
        if(!alive())return;
        String parent=level==0?"":codes[level-1];
        String url=Regions.url(level,parent);
        if(cache.containsKey(url)){list(level,auto,cache.get(url));return;}
        fetch(Regions.LABEL[level],()->{
            List<Regions> choices=Regions.parse(level,parent,HomeData.get(url));
            return ()->{cache.put(url,choices);list(level,auto,choices);};
        },()->show(level,auto),level==0?regionBack:()->show(level-1,false));
    }
    private void list(int level,boolean auto,List<Regions> options){
        int selected=Regions.unique(options,hints[level],level);
        if(auto && selected>=0 && level<3){select(level,options.get(selected));return;}
        String[] labels=new String[options.size()];
        for(int i=0;i<options.size();i++){
            Regions opt=options.get(i);labels[i]=opt.name;
            if(opt.code.equals(codes[level]))selected=i;
        }
        String title=Regions.LABEL[level];
        if(level>0 && !names[level-1].isEmpty())title+="  ·  "+names[level-1];
        if(level==3 && !names[1].isEmpty())title+=", "+names[1];
        SettingsPage menu=dialog().setTitle(title).setItems(labels,(d,i)->select(level,options.get(i)))
            .setNegativeButton(Ui.tr("Cancel"),null);
        Runnable back=level==0?regionBack:()->show(level-1,false);
        menu.setNeutralButton(Ui.tr("Back"),(d,i)->back.run()).setOnCancelListener(d->back.run());
        SettingsPage shown=menu.show();
        shown.getListView().requestFocus();
        if(selected>=0)shown.getListView().setSelection(selected);
    }
    private void select(int level,Regions option){
        if(level==3){confirm(option);return;}
        if(!codes[level].equals(option.code)){
            boolean matched=Regions.unique(Collections.singletonList(option),hints[level],level)==0;
            for(int i=level+1;i<4;i++){
                codes[i]="";names[i]="";
                if(!matched)hints[i]="";
            }
        }
        codes[level]=option.code;names[level]=option.name;
        show(level+1,true);
    }
    private void confirm(Regions choice){
        fetch(Ui.tr("Checking ")+choice.name,()->{
            String raw=HomeData.get(Bmkg.url(choice.code));
            LocationChoice place=new LocationChoice(new Regions.Location(choice.code,raw).city(),choice.code);
            String summary=weather(place,raw);
            return ()->display(place,summary,()->show(3,false));
        },()->confirm(choice),()->show(3,false));
    }
    private void preview(LocationChoice place,Runnable back){
        fetch(Ui.tr("Preview ")+place.name,()->{
            String summary=weather(place,null);
            return ()->display(place,summary,back);
        },()->preview(place,back),back);
    }
    private String weather(LocationChoice place,String cached){
        if(!place.code.isEmpty() && LocalWeather.enabled(LocalWeather.PRIMARY) && LocalWeather.enabled(LocalWeather.FORECAST)){
            try{
                String raw=cached==null?HomeData.get(Bmkg.url(place.code)):cached;
                Bmkg.Slot slot=WeatherModel.covering(Bmkg.forecast(raw,place.code),System.currentTimeMillis());
                if(slot!=null)return HomeData.degrees(slot.celsius)+"  ·  "+slot.condition+"  ·  BMKG";
            }catch(Exception unavailable){ /* Try the same fallback as the forecast. */ }
        }
        try{
            String url="https://api.open-meteo.com/v1/forecast?latitude="+place.lat+"&longitude="+place.lon+
                "&current=temperature_2m,weather_code,is_day";
            JSONObject now=new JSONObject(HomeData.get(url)).getJSONObject("current");
            return HomeData.degrees(now.getDouble("temperature_2m"))+"  ·  "+
                HomeData.condition(now.getInt("weather_code"),now.optInt("is_day",1)==1)+"  ·  Open-Meteo";
        }catch(Exception unavailable){return Ui.tr("Weather preview unavailable.");}
    }
    private void display(LocationChoice place,String summary,Runnable back){
        boolean refine="ID".equals(place.country) && place.code.isEmpty();
        String note=refine?Ui.tr("Choose a village for BMKG forecasts and alerts. Saving now uses Open-Meteo."):
            Ui.tr("Weather, air quality, sunrise and sunset, prayer times and screensaver follow this location.");
        SettingsPage box=dialog().setTitle(place.name).setMessage(place.region()+"\n\n"+summary+"\n\n"+note)
            .setNegativeButton(Ui.tr("Back"),(d,i)->back.run()).setOnCancelListener(d->back.run())
            .setPositiveButton(Ui.tr("Save location"),(d,i)->{
                SetupLocation.save(place);
                HomeData data=HomeData.get(host);
                data.settingsChanged();data.refreshIfStale();changed.run();
            });
        if(refine)box.setNeutralButton(Ui.tr("Choose village"),(d,i)->regions(place,()->display(place,summary,back),true));
        SettingsPage shown=box.show();
        shown.getButton(refine?-3:-1).requestFocus();
    }
}

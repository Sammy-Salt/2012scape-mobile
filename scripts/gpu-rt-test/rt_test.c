#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include "jaggl_common.h"
#include "jaggl_rt.h"
unsigned long long jg_gl_ns,jg_draw_ns,jg_calls,jg_draws,jg_skipped,jg_filtered_seen;
static long sum; static int swaps;
static void ex0(char*rec,uint64_t*ret){const uint64_t*w=(uint64_t*)(rec+8);sum+=(long)w[0];*ret=w[0]*2;}
static void ex1(char*rec,uint64_t*ret){const uint64_t*w=(uint64_t*)(rec+8);const char*b=rec+w[0];sum+=b[0]+b[99];}
void (*const jg_ex_table[])(char*,uint64_t*)={ex0,ex1};
const char*const jg_fn_names[]={"a","b"}; const unsigned jg_fn_count=2;
static int special(unsigned id,char*rec,uint64_t*ret){ if(id==0x7001){swaps++;jg_rt_frame_done();return 0;} if(id==0x7004){*ret=1;return 0;} if(id==0x7003)return 1; return 0;}
int main(){jg_rt_special=special;
 if(!jg_rt_start())return 1;
 char*r=jg_rt_alloc(0x7004,0,0,0);jg_rt_sync(r);printf("ping %llu\n",(unsigned long long)jg_rt_ret);
 long exp=0;
 for(int f=0;f<200;f++){
  for(int i=0;i<3000;i++){char*rec=jg_rt_alloc(0,1,0,0);((uint64_t*)(rec+8))[0]=i;exp+=i;}
  char*b;char*rec=jg_rt_alloc(1,1,100,&b);memset(b,3,100);((uint64_t*)(rec+8))[0]=b-rec;exp+=6;
  rec=jg_rt_alloc(0,1,0,0);((uint64_t*)(rec+8))[0]=7;jg_rt_sync(rec);exp+=7; if(jg_rt_ret!=14){printf("bad ret\n");return 2;}
  jg_rt_end_frame();
 }
 jg_rt_stop();
 printf("swaps %d sum ok %d\n",swaps,sum==exp);
 // restart works
 if(!jg_rt_start())return 3; r=jg_rt_alloc(0x7004,0,0,0);jg_rt_sync(r);jg_rt_stop();printf("restart ok\n");return 0;}

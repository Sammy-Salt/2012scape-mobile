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
static unsigned char gl4es_data[256], gpu_buf[256]; static int fake_unmaps;
int jg_rt_pin_cpu=-1;
static void ex2(char*rec,uint64_t*ret){const uint64_t*w=(uint64_t*)(rec+8);int off=(int)w[1],sz=(int)w[2];memcpy(gpu_buf+off,rec+w[3],sz);}   /* fake glBufferSubData */
static void ex3(char*rec,uint64_t*ret){*ret=(uint64_t)(uintptr_t)gl4es_data;}                                                              /* fake glMapBuffer */
static void ex4(char*rec,uint64_t*ret){fake_unmaps++;}                                                                                      /* fake glUnmapBuffer */
void (*const jg_ex_table[])(char*,uint64_t*)={ex0,ex1,ex2,ex3,ex4};
const char*const jg_fn_names[]={"a","b","c","d","e"}; const unsigned jg_fn_count=5;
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
 /* shadow buffers */ char *rec;
 jg_shadow_on=1; jg_bound_array=5; jg_map_bufdata(0x8892,256); memset(gl4es_data,0xAA,256);

 { void *mp; if(jg_map_async(3,0x8892,35001,&mp)){printf("shadow: async before learn?\n");return 4;}
   rec=jg_rt_alloc(3,0,0,0); jg_rt_sync(rec); unsigned char*sh=jg_map_learn(0x8892,(void*)(uintptr_t)jg_rt_ret,4);
   if(sh==gl4es_data||sh[10]!=0xAA){printf("shadow: not copied\n");return 5;}
   memset(sh,0x11,256); jg_map_unmap(0x8892,2); rec=jg_rt_alloc(0x7004,0,0,0); jg_rt_sync(rec);
   printf("shadow first map ok %d, unmaps %d\n",gpu_buf[0]==0x11&&gpu_buf[255]==0x11,fake_unmaps);
   if(!jg_map_async(3,0x8892,35001,&mp)||mp!=sh){printf("shadow: second map not instant\n");return 6;}
   unsigned char sub[16]; memset(sub,0x22,16); jg_map_subdata(0x8892,32,16,sub);   /* SubData keeps shadow in step */
   ((unsigned char*)mp)[100]=0x33; jg_map_unmap(0x8892,2); rec=jg_rt_alloc(0x7004,0,0,0); jg_rt_sync(rec);
   printf("shadow second map ok %d\n",gpu_buf[100]==0x33&&gpu_buf[32]==0x22&&gpu_buf[0]==0x11); }
 jg_rt_stop();
 printf("swaps %d sum ok %d\n",swaps,sum==exp);
 // restart works
 if(!jg_rt_start())return 3; r=jg_rt_alloc(0x7004,0,0,0);jg_rt_sync(r);jg_rt_stop();printf("restart ok\n");return 0;}

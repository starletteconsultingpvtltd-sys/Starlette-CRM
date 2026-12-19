import { createClient } from "npm:@supabase/supabase-js@2";
const corsHeaders = {"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type, x-client-info","Access-Control-Allow-Methods":"POST, OPTIONS"};
function respond(status:number,body:Record<string,unknown>){return new Response(JSON.stringify(body),{status,headers:{...corsHeaders,"Content-Type":"application/json"}})}
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS")return new Response("ok",{headers:corsHeaders});
 if(req.method!=="POST")return respond(405,{error:"Method not allowed."});
 const authorization=req.headers.get("Authorization");
 if(!authorization?.startsWith("Bearer "))return respond(401,{error:"Admin sign-in required."});
 const url=Deno.env.get("SUPABASE_URL"),anon=Deno.env.get("SUPABASE_ANON_KEY"),service=Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
 if(!url||!anon||!service)return respond(500,{error:"Supabase function environment is incomplete."});
 const callerClient=createClient(url,anon,{global:{headers:{Authorization:authorization}},auth:{persistSession:false,autoRefreshToken:false}});
 const {data:callerData,error:callerError}=await callerClient.auth.getUser();
 if(callerError||!callerData.user)return respond(401,{error:"Your Admin session is invalid. Sign in again."});
 const adminClient=createClient(url,service,{auth:{persistSession:false,autoRefreshToken:false}});
 const {data:callerProfile,error:profileError}=await adminClient.from("profiles").select("role,active").eq("id",callerData.user.id).maybeSingle();
 if(profileError||callerProfile?.role!=="Admin"||callerProfile?.active!==true)return respond(403,{error:"Only an active STARLETTE CRM Admin can create accounts."});
 let input:{full_name?:string;role?:string;email?:string;password?:string};
 try{input=await req.json()}catch{return respond(400,{error:"Invalid request body."})}
 const fullName=(input.full_name??"").trim(),role=input.role??"",email=(input.email??"").trim().toLowerCase(),password=input.password??"";
 if(fullName.length<2||fullName.length>100)return respond(400,{error:"Name must contain 2–100 characters."});
 if(!["Team Lead","Caller"].includes(role))return respond(400,{error:"Only Team Lead and Caller accounts can be created here."});
 if(!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email))return respond(400,{error:"Enter a valid email address."});
 if(password.length<8||password.length>72)return respond(400,{error:"Password must contain 8–72 characters."});
 const {data:created,error:createError}=await adminClient.auth.admin.createUser({email,password,email_confirm:true,user_metadata:{full_name:fullName}});
 if(createError||!created.user)return respond(400,{error:createError?.message??"Could not create Auth user."});
 const {data:profile,error:insertError}=await adminClient.from("profiles").insert({id:created.user.id,full_name:fullName,role,active:true,target:0,permissions:[]}).select("id,full_name,role,active,target").single();
 if(insertError||!profile){await adminClient.auth.admin.deleteUser(created.user.id);return respond(500,{error:insertError?.message??"Could not create CRM profile; Auth user was rolled back."})}
 return respond(200,{user:profile});
});

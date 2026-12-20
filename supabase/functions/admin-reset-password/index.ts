import { createClient } from "npm:@supabase/supabase-js@2";
const corsHeaders = {"Access-Control-Allow-Origin":"*","Access-Control-Allow-Headers":"authorization, apikey, content-type, x-client-info","Access-Control-Allow-Methods":"POST, OPTIONS"};
function respond(status:number,body:Record<string,unknown>){return new Response(JSON.stringify(body),{status,headers:{...corsHeaders,"Content-Type":"application/json"}})}
async function getAdmin(req:Request){
 const authorization=req.headers.get("Authorization");
 if(!authorization?.startsWith("Bearer "))return {error:respond(401,{error:"Admin sign-in required."})};
 const url=Deno.env.get("SUPABASE_URL"),anon=Deno.env.get("SUPABASE_ANON_KEY"),service=Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
 if(!url||!anon||!service)return {error:respond(500,{error:"Supabase function environment is incomplete."})};
 const callerClient=createClient(url,anon,{global:{headers:{Authorization:authorization}},auth:{persistSession:false,autoRefreshToken:false}});
 const {data:callerData,error:callerError}=await callerClient.auth.getUser();
 if(callerError||!callerData.user)return {error:respond(401,{error:"Your Admin session is invalid. Sign in again."})};
 const adminClient=createClient(url,service,{auth:{persistSession:false,autoRefreshToken:false}});
 const {data:profile,error}=await adminClient.from("profiles").select("role,active").eq("id",callerData.user.id).maybeSingle();
 if(error||profile?.role!=="Admin"||profile?.active!==true)return {error:respond(403,{error:"Only an active STARLETTE CRM Admin can manage accounts."})};
 return {adminClient,callerId:callerData.user.id};
}
Deno.serve(async(req:Request)=>{
 if(req.method==="OPTIONS")return new Response("ok",{headers:corsHeaders});
 if(req.method!=="POST")return respond(405,{error:"Method not allowed."});
 const auth=await getAdmin(req);if("error" in auth)return auth.error;
 let input:{user_id?:string;password?:string};try{input=await req.json()}catch{return respond(400,{error:"Invalid request body."})}
 const userId=(input.user_id??"").trim(),password=input.password??"";
 if(!/^[0-9a-f-]{36}$/i.test(userId))return respond(400,{error:"Select a valid account."});
 if(password.length<8||password.length>72)return respond(400,{error:"Password must contain 8–72 characters."});
 const {data:target,error:targetError}=await auth.adminClient.from("profiles").select("role").eq("id",userId).maybeSingle();
 if(targetError||!target)return respond(404,{error:"CRM account not found."});
 if(target.role==="Admin")return respond(403,{error:"Admin password cannot be changed from this screen."});
 const {error}=await auth.adminClient.auth.admin.updateUserById(userId,{password});
 if(error)return respond(400,{error:error.message});
 return respond(200,{success:true});
});

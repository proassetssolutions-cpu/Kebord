import { createClient } from "https://esm.sh/@supabase/supabase-js@2.49.1";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type, x-client-info",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const response = (body: Record<string, unknown>, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });
const supabase = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {
  auth: { persistSession: false, autoRefreshToken: false },
});
const adminEmails = new Set((Deno.env.get("ADMIN_EMAILS") || "").split(",").map(x => x.trim().toLowerCase()).filter(Boolean));
type LicenseRow = {
  id: string; issued_to: string; expires_at: string | null; allowed_packages: string[];
  modes: string[]; allow_clipboard: boolean; max_chars: number; status: string;
};
function normalizeCode(value: unknown) { return String(value || "").trim().toUpperCase().replace(/\s+/g, ""); }
async function sha256(value: string) {
  const bytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(bytes), b => b.toString(16).padStart(2, "0")).join("");
}
function generateCode() {
  const bytes = crypto.getRandomValues(new Uint8Array(32));
  let raw = ""; for (const b of bytes) raw += String.fromCharCode(b);
  return "TP-" + btoa(raw).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "").toUpperCase();
}
function clientLicense(row: LicenseRow) {
  return { id:row.id, issuedTo:row.issued_to, expiresAt:row.expires_at,
    allowedPackages:row.allowed_packages, modes:row.modes, allowClipboard:row.allow_clipboard, maxChars:row.max_chars };
}
function adminRow(row: any) {
  return { id:row.id, code_hint:row.code_hint, device_id:row.device_id, issued_to:row.issued_to,
    duration:row.duration, status:row.status, issued_at:row.issued_at, activated_at:row.activated_at, expires_at:row.expires_at };
}
async function requireAdmin(req: Request) {
  const authorization = req.headers.get("Authorization") || "";
  const token = authorization.replace(/^Bearer\s+/i, "");
  if (!token || token === Deno.env.get("SUPABASE_ANON_KEY")) throw new Error("يلزم تسجيل دخول المسؤول");
  const { data, error } = await supabase.auth.getUser(token);
  if (error || !data.user?.email) throw new Error("جلسة المسؤول غير صالحة");
  if (!adminEmails.size || !adminEmails.has(data.user.email.toLowerCase())) throw new Error("هذا الحساب غير مخوّل لإدارة التراخيص");
  return data.user;
}
function activationError(message: string) {
  if (message.includes("DEVICE_MISMATCH")) return "رمز التفعيل مرتبط بجهاز آخر.";
  if (message.includes("LICENSE_REVOKED")) return "أُلغي هذا الترخيص.";
  if (message.includes("LICENSE_EXPIRED")) return "انتهت صلاحية هذا الترخيص.";
  return "رمز التفعيل غير صحيح أو غير متاح.";
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers:cors });
  if (req.method !== "POST") return response({ok:false,error:"Method not allowed"},405);
  try {
    const body = await req.json();
    const action = String(body.action || "");
    if (action === "activate") {
      const code = normalizeCode(body.code);
      const deviceId = String(body.deviceId || "").trim();
      if (code.length < 20 || code.length > 120 || !/^TP-[A-Z0-9_-]+$/.test(code)) return response({ok:false,error:"رمز التفعيل غير صالح"},400);
      if (deviceId.length < 16 || deviceId.length > 128) return response({ok:false,error:"معرّف التثبيت غير صالح"},400);
      const { data, error } = await supabase.rpc("activate_license", {p_code_hash:await sha256(code),p_device_id:deviceId});
      if (error || !data?.length) return response({ok:false,error:activationError(error?.message || "NOT_FOUND")},403);
      return response({ok:true,license:clientLicense(data[0] as LicenseRow)});
    }
    if (action === "status") {
      const deviceId = String(body.deviceId || "").trim();
      if (deviceId.length < 16 || deviceId.length > 128) return response({ok:false,error:"معرّف التثبيت غير صالح"},400);
      const {data,error}=await supabase.from("licenses").select("id,issued_to,expires_at,allowed_packages,modes,allow_clipboard,max_chars,status")
        .eq("device_id",deviceId).eq("status","active").order("activated_at",{ascending:false}).limit(1).maybeSingle();
      if(error)throw error;
      if(!data)return response({ok:false,error:"لا يوجد ترخيص نشط لهذا التثبيت"},403);
      if(data.expires_at && Date.parse(data.expires_at)<=Date.now()) {
        await supabase.from("licenses").update({status:"expired",updated_at:new Date().toISOString()}).eq("id",data.id).eq("status","active");
        return response({ok:false,error:"انتهت صلاحية الترخيص"},403);
      }
      return response({ok:true,license:clientLicense(data as LicenseRow)});
    }

    // All management routes require both an authenticated Supabase user and explicit server-side allowlisting.
    const admin = await requireAdmin(req);
    if(action==="issue") {
      const deviceId=String(body.deviceId||"").trim();
      const duration=String(body.duration||"");
      if(deviceId.length<16||deviceId.length>128)return response({ok:false,error:"أدخل Device ID صالحاً."},400);
      if(!["day","month","year","lifetime"].includes(duration))return response({ok:false,error:"مدة الترخيص غير مدعومة."},400);
      const code=generateCode();
      const packages=Array.isArray(body.allowedPackages)?body.allowedPackages.map((x:unknown)=>String(x).trim()).filter(Boolean).slice(0,50):["*"];
      const maxChars=Math.max(1,Math.min(1_000_000,Number(body.maxChars)||50_000));
      const {data,error}=await supabase.from("licenses").insert({
        code_hash:await sha256(code),code_hint:code.slice(-6),device_id:deviceId,
        issued_to:String(body.issuedTo||"").slice(0,120),duration,allowed_packages:packages.length?packages:["*"],
        max_chars:maxChars,issued_by:admin.id,status:"issued",
      }).select("id,code_hint,device_id,issued_to,duration,status,issued_at,activated_at,expires_at").single();
      if(error)throw error;
      return response({ok:true,code,license:adminRow(data)});
    }
    if(action==="list") {
      const {data,error}=await supabase.from("licenses").select("id,code_hint,device_id,issued_to,duration,status,issued_at,activated_at,expires_at")
        .order("issued_at",{ascending:false}).limit(200);
      if(error)throw error;
      return response({ok:true,licenses:(data||[]).map(adminRow)});
    }
    if(action==="search") {
      const query=String(body.query||"").trim();
      if(query.length<2||query.length>160)return response({ok:false,error:"أدخل عبارة بحث من حرفين على الأقل."},400);
      let rows:any[]=[];
      if(/^TP-[A-Z0-9_-]+$/i.test(query)) {
        const {data,error}=await supabase.from("licenses").select("id,code_hint,device_id,issued_to,duration,status,issued_at,activated_at,expires_at")
          .eq("code_hash",await sha256(normalizeCode(query))).limit(10);
        if(error)throw error; rows=data||[];
      } else {
        const safe=query.replace(/[%_]/g,"\\$&");
        const {data,error}=await supabase.from("licenses").select("id,code_hint,device_id,issued_to,duration,status,issued_at,activated_at,expires_at")
          .ilike("device_id",`%${safe}%`).order("issued_at",{ascending:false}).limit(100);
        if(error)throw error; rows=data||[];
      }
      return response({ok:true,licenses:rows.map(adminRow)});
    }
    if(action==="revoke") {
      const id=String(body.licenseId||"");
      if(!/^[0-9a-f-]{36}$/i.test(id))return response({ok:false,error:"معرّف الترخيص غير صالح."},400);
      const {data,error}=await supabase.from("licenses").update({status:"revoked",revoked_at:new Date().toISOString(),updated_at:new Date().toISOString()})
        .eq("id",id).neq("status","revoked").select("id").maybeSingle();
      if(error)throw error;
      if(!data)return response({ok:false,error:"لم يُعثر على ترخيص قابل للإلغاء."},404);
      return response({ok:true});
    }
    return response({ok:false,error:"الإجراء غير معروف"},400);
  } catch(e) {
    const message=e instanceof Error?e.message:"حدث خطأ داخلي";
    const status=message.includes("تسجيل دخول")||message.includes("جلسة")||message.includes("مخوّل")?401:500;
    return response({ok:false,error:message},status);
  }
});

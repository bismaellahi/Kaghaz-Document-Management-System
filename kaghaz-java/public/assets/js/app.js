/* Kaghaz DMS — application shell, authentication, dashboard, notifications, profile. */
(function () {
  'use strict';

  const K = window.K;
  const boot = window.__KAGHAZ__ || {};

  const I18N = {
    en: {
      'brand.tagline': 'Document management, considered',
      'nav.workspace': 'Workspace', 'nav.account': 'Account', 'nav.administration': 'Administration',
      'nav.dashboard': 'Dashboard', 'nav.documents': 'Documents', 'nav.shared': 'Shared with me', 'nav.folders': 'Folders',
      'nav.trash': 'Trash', 'nav.notifications': 'Notifications', 'nav.profile': 'Profile & security', 'nav.about': 'About & Team',
      'nav.overview': 'Overview', 'nav.users': 'Users', 'nav.alldocs': 'All documents', 'nav.organize': 'Categories & folders',
      'nav.settings': 'Settings', 'nav.audit': 'Audit log', 'nav.backups': 'Backups', 'nav.ediscovery': 'eDiscovery',
      'common.search': 'Search documents and content…', 'common.upload': 'Upload document', 'common.cancel': 'Cancel', 'common.save': 'Save',
      'common.delete': 'Delete', 'common.edit': 'Edit', 'common.close': 'Close', 'common.download': 'Download', 'common.open': 'Open',
      'common.loading': 'Loading…', 'common.view_all': 'View all', 'common.signout': 'Sign out', 'common.apply': 'Apply', 'common.clear': 'Clear',
      'auth.kicker': 'Secure workspace', 'auth.welcome': 'Welcome back', 'auth.welcome_sub': 'Sign in to your document workspace.',
      'auth.create': 'Create your account', 'auth.create_sub': 'Start with 100 MB of encrypted storage and a tidy workflow.',
      'auth.email': 'Email address', 'auth.password': 'Password', 'auth.name': 'Full name', 'auth.confirm': 'Confirm password',
      'auth.signin': 'Sign in', 'auth.signup': 'Create account', 'auth.forgot': 'Forgot password?', 'auth.no_account': 'New to Kaghaz?',
      'auth.have_account': 'Already have an account?', 'auth.forgot_title': 'Reset your password', 'auth.forgot_sub': 'We will email a 6-digit code if the address belongs to an active account.',
      'auth.send_code': 'Send reset code', 'auth.otp_title': 'Check your inbox', 'auth.otp_sub': 'Enter the 6-digit code we sent to {email}. It expires in 10 minutes.',
      'auth.totp_title': 'Open your authenticator app', 'auth.totp_sub': 'Enter the 6-digit code for {email}, or one of your backup codes.',
      'auth.verify': 'Verify and sign in', 'auth.resend': 'Send a new code', 'auth.back': 'Back to sign in', 'auth.reset_title': 'Choose a new password',
      'auth.reset_sub': 'Enter the code sent to {email} and choose a new password.', 'auth.reset_btn': 'Change password',
      'auth.dev_otp': 'Local debug mode: your code is {code}', 'auth.autofill': 'Autofill code', 'auth.demo_title': 'Demo accounts', 'auth.demo_sub': 'Local debug mode only. Click an account to sign in.',
      
      'dash.greeting': 'Welcome back, {name}', 'dash.sub': 'Here is what is moving in your workspace today.', 'dash.mydocs': 'My documents',
      'dash.shared': 'Shared with me', 'dash.review': 'In review', 'dash.storage': 'Storage used', 'dash.recent': 'Recent documents',
      'dash.recent_sub': 'The latest files you own, sorted by activity.', 'dash.uploads': 'Upload activity', 'dash.uploads_sub': 'Documents you added in the last 14 days.',
      'dash.status': 'Workflow snapshot', 'dash.status_sub': 'Your documents by approval stage.', 'dash.free_space': '{free} still available',
      'dash.empty_recent': 'No documents yet', 'dash.empty_recent_sub': 'Upload your first file to start a version history and workflow.',
      'dash.upload_first': 'Upload your first document', 'dash.quick_upload': 'Quick upload', 'dash.workspace_tip': 'Workspace tip'
    },
    ur: {
      'brand.tagline': 'دستاویزات کا منظم انتظام',
      'nav.workspace': 'ورک اسپیس', 'nav.account': 'اکاؤنٹ', 'nav.administration': 'انتظامیہ',
      'nav.dashboard': 'ڈیش بورڈ', 'nav.documents': 'دستاویزات', 'nav.shared': 'مجھ سے شیئر کی گئی', 'nav.folders': 'فولڈرز',
      'nav.trash': 'ردی کی ٹوکری', 'nav.notifications': 'اطلاعات', 'nav.profile': 'پروفائل اور سیکیورٹی', 'nav.about': 'ہمارے بارے میں اور ٹیم',
      'nav.overview': 'جائزہ', 'nav.users': 'صارفین', 'nav.alldocs': 'تمام دستاویزات', 'nav.organize': 'زمرے اور فولڈرز',
      'nav.settings': 'ترتیبات', 'nav.audit': 'آڈٹ لاگ', 'nav.backups': 'بیک اپ', 'nav.ediscovery': 'ای ڈسکوری',
      'common.search': 'دستاویزات اور مواد تلاش کریں…', 'common.upload': 'دستاویز اپ لوڈ کریں', 'common.cancel': 'منسوخ کریں', 'common.save': 'محفوظ کریں',
      'common.delete': 'حذف کریں', 'common.edit': 'ترمیم', 'common.close': 'بند کریں', 'common.download': 'ڈاؤن لوڈ', 'common.open': 'کھولیں',
      'common.loading': 'لوڈ ہو رہا ہے…', 'common.view_all': 'سب دیکھیں', 'common.signout': 'سائن آؤٹ', 'common.apply': 'لاگو کریں', 'common.clear': 'صاف کریں',
      'auth.kicker': 'محفوظ ورک اسپیس', 'auth.welcome': 'خوش آمدید', 'auth.welcome_sub': 'اپنے دستاویز ورک اسپیس میں سائن ان کریں۔',
      'auth.create': 'اپنا اکاؤنٹ بنائیں', 'auth.create_sub': '100 ایم بی محفوظ اسٹوریج اور آسان ورک فلو کے ساتھ شروع کریں۔',
      'auth.email': 'ای میل پتہ', 'auth.password': 'پاس ورڈ', 'auth.name': 'پورا نام', 'auth.confirm': 'پاس ورڈ دوبارہ لکھیں',
      'auth.signin': 'سائن ان', 'auth.signup': 'اکاؤنٹ بنائیں', 'auth.forgot': 'پاس ورڈ بھول گئے؟', 'auth.no_account': 'کیا آپ کاغذ پر نئے ہیں؟',
      'auth.have_account': 'پہلے سے اکاؤنٹ ہے؟', 'auth.forgot_title': 'پاس ورڈ دوبارہ سیٹ کریں', 'auth.forgot_sub': 'اگر یہ پتہ کسی فعال اکاؤنٹ کا ہے تو ہم 6 ہندسوں کا کوڈ ای میل کریں گے۔',
      'auth.send_code': 'ری سیٹ کوڈ بھیجیں', 'auth.otp_title': 'اپنا ان باکس دیکھیں', 'auth.otp_sub': '{email} پر بھیجا گیا 6 ہندسوں کا کوڈ لکھیں۔ یہ 10 منٹ میں ختم ہو جائے گا۔',
      'auth.totp_title': 'اپنی آتھنٹیکیٹر ایپ کھولیں', 'auth.totp_sub': '{email} کے لیے 6 ہندسوں کا کوڈ یا اپنا کوئی بیک اپ کوڈ لکھیں۔',
      'auth.verify': 'تصدیق کریں اور سائن ان کریں', 'auth.resend': 'نیا کوڈ بھیجیں', 'auth.back': 'سائن ان پر واپس جائیں', 'auth.reset_title': 'نیا پاس ورڈ منتخب کریں',
      'auth.reset_sub': '{email} پر بھیجا گیا کوڈ لکھیں اور نیا پاس ورڈ منتخب کریں۔', 'auth.reset_btn': 'پاس ورڈ تبدیل کریں',
      'auth.dev_otp': 'لوکل ڈیبگ موڈ: آپ کا کوڈ {code} ہے', 'auth.autofill': 'کوڈ بھر دیں', 'auth.demo_title': 'ڈیمو اکاؤنٹس', 'auth.demo_sub': 'صرف لوکل ڈیبگ موڈ۔ سائن ان کے لیے اکاؤنٹ پر کلک کریں۔',
      
      'dash.greeting': 'خوش آمدید، {name}', 'dash.sub': 'آج آپ کے ورک اسپیس میں یہ ہو رہا ہے۔', 'dash.mydocs': 'میری دستاویزات',
      'dash.shared': 'مجھ سے شیئر کی گئی', 'dash.review': 'زیر جائزہ', 'dash.storage': 'استعمال شدہ اسٹوریج', 'dash.recent': 'حالیہ دستاویزات',
      'dash.recent_sub': 'آپ کی تازہ ترین فائلیں، سرگرمی کے مطابق۔', 'dash.uploads': 'اپ لوڈ سرگرمی', 'dash.uploads_sub': 'پچھلے 14 دنوں میں شامل کی گئی دستاویزات۔',
      'dash.status': 'ورک فلو کا خلاصہ', 'dash.status_sub': 'منظوری کے مرحلے کے مطابق آپ کی دستاویزات۔', 'dash.free_space': '{free} اب بھی دستیاب ہے',
      'dash.empty_recent': 'ابھی کوئی دستاویز نہیں', 'dash.empty_recent_sub': 'ورژن ہسٹری اور ورک فلو شروع کرنے کے لیے پہلی فائل اپ لوڈ کریں۔',
      'dash.upload_first': 'پہلی دستاویز اپ لوڈ کریں', 'dash.quick_upload': 'فوری اپ لوڈ', 'dash.workspace_tip': 'ورک اسپیس ٹپ'
    },
    ar: {
      'brand.tagline': 'إدارة مستندات متقنة',
      'nav.workspace': 'مساحة العمل', 'nav.account': 'الحساب', 'nav.administration': 'الإدارة',
      'nav.dashboard': 'لوحة التحكم', 'nav.documents': 'المستندات', 'nav.shared': 'تمت مشاركتها معي', 'nav.folders': 'المجلدات',
      'nav.trash': 'سلة المحذوفات', 'nav.notifications': 'الإشعارات', 'nav.profile': 'الملف الشخصي والأمان', 'nav.about': 'من نحن والفريق',
      'nav.overview': 'نظرة عامة', 'nav.users': 'المستخدمون', 'nav.alldocs': 'جميع المستندات', 'nav.organize': 'الفئات والمجلدات',
      'nav.settings': 'الإعدادات', 'nav.audit': 'سجل التدقيق', 'nav.backups': 'النسخ الاحتياطي', 'nav.ediscovery': 'الاستكشاف الإلكتروني',
      'common.search': 'ابحث في المستندات والمحتوى…', 'common.upload': 'رفع مستند', 'common.cancel': 'إلغاء', 'common.save': 'حفظ',
      'common.delete': 'حذف', 'common.edit': 'تعديل', 'common.close': 'إغلاق', 'common.download': 'تنزيل', 'common.open': 'فتح',
      'common.loading': 'جارٍ التحميل…', 'common.view_all': 'عرض الكل', 'common.signout': 'تسجيل الخروج', 'common.apply': 'تطبيق', 'common.clear': 'مسح',
      'auth.kicker': 'مساحة عمل آمنة', 'auth.welcome': 'مرحبًا بعودتك', 'auth.welcome_sub': 'سجّل الدخول إلى مساحة مستنداتك.',
      'auth.create': 'أنشئ حسابك', 'auth.create_sub': 'ابدأ بمساحة تخزين مشفرة 100 ميغابايت وسير عمل منظم.',
      'auth.email': 'البريد الإلكتروني', 'auth.password': 'كلمة المرور', 'auth.name': 'الاسم الكامل', 'auth.confirm': 'تأكيد كلمة المرور',
      'auth.signin': 'تسجيل الدخول', 'auth.signup': 'إنشاء حساب', 'auth.forgot': 'نسيت كلمة المرور؟', 'auth.no_account': 'جديد على كاغاز؟',
      'auth.have_account': 'لديك حساب بالفعل؟', 'auth.forgot_title': 'إعادة تعيين كلمة المرور', 'auth.forgot_sub': 'سنرسل رمزًا من 6 أرقام إذا كان العنوان يخص حسابًا نشطًا.',
      'auth.send_code': 'إرسال رمز الإعادة', 'auth.otp_title': 'تحقق من بريدك', 'auth.otp_sub': 'أدخل الرمز المكون من 6 أرقام المرسل إلى {email}. تنتهي صلاحيته خلال 10 دقائق.',
      'auth.totp_title': 'افتح تطبيق المصادقة', 'auth.totp_sub': 'أدخل الرمز المكون من 6 أرقام لحساب {email} أو أحد رموز النسخ الاحتياطي.',
      'auth.verify': 'تحقق وسجّل الدخول', 'auth.resend': 'إرسال رمز جديد', 'auth.back': 'العودة لتسجيل الدخول', 'auth.reset_title': 'اختر كلمة مرور جديدة',
      'auth.reset_sub': 'أدخل الرمز المرسل إلى {email} واختر كلمة مرور جديدة.', 'auth.reset_btn': 'تغيير كلمة المرور',
      'auth.dev_otp': 'وضع التصحيح المحلي: رمزك هو {code}', 'auth.autofill': 'ملء الرمز', 'auth.demo_title': 'حسابات تجريبية', 'auth.demo_sub': 'وضع التصحيح المحلي فقط. اضغط على حساب لتسجيل الدخول.',
      
      'dash.greeting': 'مرحبًا بعودتك، {name}', 'dash.sub': 'إليك ما يتحرك في مساحة عملك اليوم.', 'dash.mydocs': 'مستنداتي',
      'dash.shared': 'مشترك معي', 'dash.review': 'قيد المراجعة', 'dash.storage': 'التخزين المستخدم', 'dash.recent': 'أحدث المستندات',
      'dash.recent_sub': 'أحدث الملفات التي تملكها حسب النشاط.', 'dash.uploads': 'نشاط الرفع', 'dash.uploads_sub': 'المستندات التي أضفتها خلال آخر 14 يومًا.',
      'dash.status': 'ملخص سير العمل', 'dash.status_sub': 'مستنداتك حسب مرحلة الاعتماد.', 'dash.free_space': 'لا يزال {free} متاحًا',
      'dash.empty_recent': 'لا توجد مستندات بعد', 'dash.empty_recent_sub': 'ارفع ملفك الأول لبدء سجل الإصدارات وسير العمل.',
      'dash.upload_first': 'ارفع مستندك الأول', 'dash.quick_upload': 'رفع سريع', 'dash.workspace_tip': 'نصيحة مساحة العمل'
    },
    zh: {
      'brand.tagline': '细致入微的文档管理',
      'nav.workspace': '工作区', 'nav.account': '账户', 'nav.administration': '管理',
      'nav.dashboard': '仪表板', 'nav.documents': '文档', 'nav.shared': '与我共享', 'nav.folders': '文件夹',
      'nav.trash': '回收站', 'nav.notifications': '通知', 'nav.profile': '个人资料与安全', 'nav.about': '关于与团队',
      'nav.overview': '概览', 'nav.users': '用户', 'nav.alldocs': '所有文档', 'nav.organize': '分类与文件夹',
      'nav.settings': '设置', 'nav.audit': '审计日志', 'nav.backups': '备份', 'nav.ediscovery': '电子取证',
      'common.search': '搜索文档和内容…', 'common.upload': '上传文档', 'common.cancel': '取消', 'common.save': '保存',
      'common.delete': '删除', 'common.edit': '编辑', 'common.close': '关闭', 'common.download': '下载', 'common.open': '打开',
      'common.loading': '加载中…', 'common.view_all': '查看全部', 'common.signout': '退出登录', 'common.apply': '应用', 'common.clear': '清除',
      'auth.kicker': '安全工作区', 'auth.welcome': '欢迎回来', 'auth.welcome_sub': '登录您的文档工作区。',
      'auth.create': '创建账户', 'auth.create_sub': '从 100 MB 加密存储和整洁的工作流开始。',
      'auth.email': '邮箱地址', 'auth.password': '密码', 'auth.name': '姓名', 'auth.confirm': '确认密码',
      'auth.signin': '登录', 'auth.signup': '创建账户', 'auth.forgot': '忘记密码？', 'auth.no_account': '初次使用 Kaghaz？',
      'auth.have_account': '已有账户？', 'auth.forgot_title': '重置密码', 'auth.forgot_sub': '如果该邮箱属于有效账户，我们会发送 6 位验证码。',
      'auth.send_code': '发送重置码', 'auth.otp_title': '查看收件箱', 'auth.otp_sub': '输入发送到 {email} 的 6 位验证码。验证码 10 分钟内有效。',
      'auth.totp_title': '打开身份验证器应用', 'auth.totp_sub': '输入 {email} 的 6 位验证码，或一个备用代码。',
      'auth.verify': '验证并登录', 'auth.resend': '发送新验证码', 'auth.back': '返回登录', 'auth.reset_title': '设置新密码',
      'auth.reset_sub': '输入发送到 {email} 的验证码并设置新密码。', 'auth.reset_btn': '修改密码',
      'auth.dev_otp': '本地调试模式：您的验证码是 {code}', 'auth.autofill': '自动填入', 'auth.demo_title': '演示账户', 'auth.demo_sub': '仅限本地调试模式。点击账户即可登录。',
      
      'dash.greeting': '欢迎回来，{name}', 'dash.sub': '以下是今天工作区的最新动态。', 'dash.mydocs': '我的文档',
      'dash.shared': '与我共享', 'dash.review': '审核中', 'dash.storage': '已用存储', 'dash.recent': '最近文档',
      'dash.recent_sub': '您拥有的最新文件，按活动排序。', 'dash.uploads': '上传活动', 'dash.uploads_sub': '您在过去 14 天添加的文档。',
      'dash.status': '工作流概览', 'dash.status_sub': '按审批阶段划分的文档。', 'dash.free_space': '仍有 {free} 可用',
      'dash.empty_recent': '还没有文档', 'dash.empty_recent_sub': '上传第一个文件以开始版本历史和工作流。',
      'dash.upload_first': '上传第一份文档', 'dash.quick_upload': '快速上传', 'dash.workspace_tip': '工作区提示'
    }
  };

  const TIMEZONES = [
    'UTC', 'Asia/Karachi', 'Asia/Dubai', 'Asia/Riyadh', 'Asia/Kolkata', 'Asia/Dhaka', 'Asia/Singapore', 'Asia/Kuala_Lumpur',
    'Asia/Shanghai', 'Asia/Tokyo', 'Asia/Seoul', 'Europe/London', 'Europe/Dublin', 'Europe/Paris', 'Europe/Berlin', 'Europe/Madrid',
    'Europe/Rome', 'Europe/Amsterdam', 'Europe/Stockholm', 'Europe/Istanbul', 'Africa/Cairo', 'Africa/Lagos', 'Africa/Nairobi',
    'Africa/Johannesburg', 'America/New_York', 'America/Chicago', 'America/Denver', 'America/Los_Angeles', 'America/Toronto',
    'America/Sao_Paulo', 'America/Mexico_City', 'Australia/Sydney', 'Pacific/Auckland'
  ];

  const App = {
    user: null, settings: null, storage: null, server: null, unread: 0, metaCache: null,
    lang: 'en', route: { path: '/dashboard', query: {} }, authMode: 'signin', authCtx: {},
    charts: [], activeReload: null, _timers: { idle: null, poll: null }, _meTimer: null, _unauthorizedShown: false
  };
  window.App = App;

  App.t = function (key, vars) {
    const dict = I18N[App.lang] || I18N.en;
    let text = dict[key] !== undefined ? dict[key] : (I18N.en[key] !== undefined ? I18N.en[key] : key);
    Object.keys(vars || {}).forEach((name) => { text = text.replace(new RegExp('\\{' + name + '\\}', 'g'), String(vars[name])); });
    return text;
  };

  App.applyDir = function () {
    document.documentElement.lang = App.lang;
    document.documentElement.dir = (App.lang === 'ur' || App.lang === 'ar') ? 'rtl' : 'ltr';
  };

  App.applyMe = function (res) {
    App.user = res.user;
    App.settings = res.settings || App.settings;
    App.storage = res.storage || App.storage;
    App.server = res.server || App.server;
    App.unread = res.unread || 0;
    if (res.user && res.user.language && ['en', 'ur', 'ar', 'zh'].includes(res.user.language) && !localStorage.getItem('kaghaz_lang')) {
      App.lang = res.user.language;
      App.applyDir();
    }
    document.title = (App.t('nav.dashboard') + ' · ' + (App.settings.site_name || 'Kaghaz DMS'));
  };

  App.updateBadges = function () {
    document.querySelectorAll('.js-unread').forEach((el) => { el.textContent = App.unread > 99 ? '99+' : String(App.unread || 0); el.hidden = !App.unread; });
    const navBadge = document.getElementById('nav-unread');
    if (navBadge) { navBadge.textContent = App.unread > 99 ? '99+' : String(App.unread || 0); navBadge.hidden = !App.unread; }
  };

  App.setLanguage = function (lang, options) {
    if (!I18N[lang]) return;
    const opts = options || {};
    App.lang = lang;
    localStorage.setItem('kaghaz_lang', lang);
    App.applyDir();
    document.querySelectorAll('.js-lang').forEach((sel) => { sel.value = lang; });
    if (opts.persist && App.user) {
      K.api('/profile', { method: 'PUT', body: { language: lang } }).then(() => { if (App.user) App.user.language = lang; }).catch(() => {});
    }
    if (App.user) { App.updateChrome(); App.renderRoute(); }
    else if (App.authMode) { App.showAuth(App.authMode, App.authCtx); }
  };

  // ---------------------------------------------------------------------
  // Charts
  // ---------------------------------------------------------------------
  App.destroyCharts = function () {
    App.charts.forEach((chart) => { try { chart.destroy(); } catch (e) { /* ignore */ } });
    App.charts = [];
  };

  App.chart = function (canvasId, config) {
    const canvas = document.getElementById(canvasId);
    if (!canvas) return null;
    if (!window.Chart) {
      const box = canvas.parentElement;
      if (box) box.innerHTML = '<div class="chart-fallback">Chart.js did not load. Check that assets/vendor/chart.umd.min.js exists.</div>';
      return null;
    }
    window.Chart.defaults.font.family = "'Avenir Next', 'Segoe UI', system-ui, sans-serif";
    window.Chart.defaults.color = '#a5b4fc';
    window.Chart.defaults.font.size = 12;
    const options = config.options || {};
    options.responsive = true;
    options.maintainAspectRatio = false;
    config.options = options;
    try {
      const chart = new window.Chart(canvas.getContext('2d'), config);
      App.charts.push(chart);
      return chart;
    } catch (e) {
      console.warn('Chart error', e);
      return null;
    }
  };

  App.chartGrid = function (axis) {
    return { color: 'rgba(255, 255, 255, 0.1)', drawTicks: false };
  };

  // ---------------------------------------------------------------------
  // Authentication screen
  // ---------------------------------------------------------------------
  App.langSelectHtml = function (id) {
    return '<label class="sr-only" for="' + id + '">Language</label><select id="' + id + '" class="lang-select js-lang" aria-label="Language">' +
      Object.keys(boot.languages || { en: 'English' }).map((code) => '<option value="' + code + '"' + (code === App.lang ? ' selected' : '') + '>' + K.esc(boot.languages[code]) + '</option>').join('') + '</select>';
  };

  App.authFormHtml = function (mode, ctx) {
    const t = App.t;
    if (mode === 'signin') {
      return '<form id="auth-form" class="auth-form" novalidate>' +
        '<div class="field"><label for="auth-email">' + K.esc(t('auth.email')) + '</label><input id="auth-email" name="email" type="email" autocomplete="username" required autofocus placeholder="you@company.com"></div>' +
        '<div class="field"><div class="field-label-row"><label for="auth-password">' + K.esc(t('auth.password')) + '</label><button type="button" class="link-btn" data-auth-link="forgot">' + K.esc(t('auth.forgot')) + '</button></div>' +
        '<input id="auth-password" name="password" type="password" autocomplete="current-password" required placeholder="At least 8 characters"></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<button type="submit" class="btn btn-primary btn-block btn-lg">' + K.esc(t('auth.signin')) + ' ' + K.icon('arrowRight') + '</button>' +
        '<p class="auth-switch">' + K.esc(t('auth.no_account')) + ' <button type="button" class="link-btn strong" data-auth-link="signup">' + K.esc(t('auth.create')) + '</button></p></form>';
    }
    if (mode === 'signup') {
      return '<form id="auth-form" class="auth-form" novalidate>' +
        '<div class="field"><label for="auth-name">' + K.esc(t('auth.name')) + '</label><input id="auth-name" name="name" type="text" autocomplete="name" required autofocus placeholder="Ayesha Khan"></div>' +
        '<div class="field"><label for="auth-email">' + K.esc(t('auth.email')) + '</label><input id="auth-email" name="email" type="email" autocomplete="email" required placeholder="you@company.com"></div>' +
        '<div class="form-grid two"><div class="field"><label for="auth-password">' + K.esc(t('auth.password')) + '</label><input id="auth-password" name="password" type="password" autocomplete="new-password" required placeholder="8+ chars, letter & number"></div>' +
        '<div class="field"><label for="auth-confirm">' + K.esc(t('auth.confirm')) + '</label><input id="auth-confirm" name="confirm" type="password" autocomplete="new-password" required placeholder="Repeat password"></div></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<button type="submit" class="btn btn-primary btn-block btn-lg">' + K.esc(t('auth.signup')) + ' ' + K.icon('arrowRight') + '</button>' +
        '<p class="auth-switch">' + K.esc(t('auth.have_account')) + ' <button type="button" class="link-btn strong" data-auth-link="signin">' + K.esc(t('auth.signin')) + '</button></p></form>';
    }
    if (mode === 'otp') {
      const otp = ctx.dev_otp || '';
      const totp = ctx.method === 'totp';
      return '<form id="auth-form" class="auth-form" novalidate>' +
        (otp ? '<div class="dev-otp" role="status"><div><strong>' + K.icon('key') + ' ' + K.esc(t('auth.dev_otp', { code: otp })) + '</strong><span>Also written to storage/logs/mail.log. Turn off APP_DEBUG in production.</span></div><button type="button" class="btn btn-secondary btn-sm" data-auth-action="autofill">' + K.esc(t('auth.autofill')) + '</button></div>' : '') +
        '<div class="field"><label for="auth-otp">' + (totp ? 'Authenticator or backup code' : '6-digit code') + '</label><input id="auth-otp" name="otp" class="otp-input" type="text"' + (totp ? ' maxlength="11"' : ' inputmode="numeric" pattern="[0-9]*" maxlength="6"') + ' autocomplete="one-time-code" required autofocus placeholder="••••••"></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<button type="submit" class="btn btn-primary btn-block btn-lg">' + K.esc(t('auth.verify')) + ' ' + K.icon('arrowRight') + '</button>' +
        '<div class="auth-row-actions">' + (totp ? '' : '<button type="button" class="link-btn" data-auth-action="resend">' + K.esc(t('auth.resend')) + '</button>') + '<button type="button" class="link-btn" data-auth-link="signin">' + K.esc(t('auth.back')) + '</button></div></form>';
    }
    if (mode === 'forgot') {
      return '<form id="auth-form" class="auth-form" novalidate>' +
        '<div class="field"><label for="auth-email">' + K.esc(t('auth.email')) + '</label><input id="auth-email" name="email" type="email" autocomplete="email" required autofocus placeholder="you@company.com"></div>' +
        '<div class="form-error-box" hidden></div>' +
        '<button type="submit" class="btn btn-primary btn-block btn-lg">' + K.esc(t('auth.send_code')) + ' ' + K.icon('arrowRight') + '</button>' +
        '<p class="auth-switch"><button type="button" class="link-btn strong" data-auth-link="signin">' + K.icon('arrowLeft') + ' ' + K.esc(t('auth.back')) + '</button></p></form>';
    }
    // reset
    const otp = ctx.dev_otp || '';
    return '<form id="auth-form" class="auth-form" novalidate>' +
      (otp ? '<div class="dev-otp" role="status"><div><strong>' + K.icon('key') + ' ' + K.esc(t('auth.dev_otp', { code: otp })) + '</strong><span>Also written to storage/logs/mail.log.</span></div><button type="button" class="btn btn-secondary btn-sm" data-auth-action="autofill">' + K.esc(t('auth.autofill')) + '</button></div>' : '') +
      '<div class="field"><label for="auth-otp">6-digit reset code</label><input id="auth-otp" name="otp" class="otp-input" type="text" inputmode="numeric" pattern="[0-9]*" maxlength="6" autocomplete="one-time-code" required autofocus placeholder="••••••"></div>' +
      '<div class="form-grid two"><div class="field"><label for="auth-password">' + K.esc(t('auth.password')) + '</label><input id="auth-password" name="password" type="password" autocomplete="new-password" required placeholder="8+ chars, letter & number"></div>' +
      '<div class="field"><label for="auth-confirm">' + K.esc(t('auth.confirm')) + '</label><input id="auth-confirm" name="confirm" type="password" autocomplete="new-password" required placeholder="Repeat password"></div></div>' +
      '<div class="form-error-box" hidden></div>' +
      '<button type="submit" class="btn btn-primary btn-block btn-lg">' + K.esc(t('auth.reset_btn')) + ' ' + K.icon('arrowRight') + '</button>' +
      '<div class="auth-row-actions"><button type="button" class="link-btn" data-auth-action="resend-reset">' + K.esc(t('auth.resend')) + '</button><button type="button" class="link-btn" data-auth-link="signin">' + K.esc(t('auth.back')) + '</button></div></form>';
  };

  App.showAuth = function (mode, ctx) {
    App.authMode = mode || 'signin';
    App.authCtx = ctx || {};
    App.user = null;
    window.KAGHAZ_AUTHED = false;
    App.stopTimers();
    App.destroyCharts();
    App.applyDir();
    K.closeAllModals();
    const t = App.t;
    const titleMap = {
      signin: [t('auth.welcome'), t('auth.welcome_sub')],
      signup: [t('auth.create'), t('auth.create_sub')],
      otp: App.authCtx.method === 'totp'
        ? [t('auth.totp_title'), t('auth.totp_sub', { email: App.authCtx.email || 'your email' })]
        : [t('auth.otp_title'), t('auth.otp_sub', { email: App.authCtx.email || 'your email' })],
      forgot: [t('auth.forgot_title'), t('auth.forgot_sub')],
      reset: [t('auth.reset_title'), t('auth.reset_sub', { email: App.authCtx.email || 'your email' })]
    };
    const heading = titleMap[App.authMode] || titleMap.signin;
    const kicker = App.authMode === 'signin' || App.authMode === 'otp' ? t('auth.kicker') : App.authMode === 'signup' ? 'Create an account' : 'Account recovery';
    let demo = '';
    if (App.authMode === 'signin' && Array.isArray(boot.demo) && boot.demo.length) {
      demo = '<div class="demo-box"><div class="demo-box-head"><strong>' + K.esc(t('auth.demo_title')) + '</strong><span>' + K.esc(t('auth.demo_sub')) + '</span></div><div class="demo-buttons">' +
        boot.demo.map((u, i) => '<button type="button" class="demo-btn" data-demo-index="' + i + '"><span class="demo-role role-' + K.esc(u.role) + '">' + K.esc(u.role) + '</span><span class="demo-email">' + K.esc(u.email) + '</span></button>').join('') + '</div></div>';
    }
    document.getElementById('app').innerHTML =
      '<div class="auth-screen">' +
        '<main class="auth-panel" id="auth-main"><div class="auth-card">' +
          '<div class="auth-card-top"><div class="brand"><span class="brand-mark" aria-hidden="true">' + K.icon('file') + '</span><span class="brand-name">Kaghaz <em>DMS</em></span></div>' + App.langSelectHtml('auth-lang') + '</div>' +
          '<div class="auth-card-head"><p class="eyebrow">' + K.esc(kicker) + '</p><h2>' + K.esc(heading[0]) + '</h2><p class="auth-sub">' + K.esc(heading[1]) + '</p></div>' +
          App.authFormHtml(App.authMode, App.authCtx) + demo +
        '</div><p class="auth-foot">' + K.esc(boot.site_name || 'Kaghaz DMS') + ' · Secure document management</p></main>' +
      '</div>';
    App.bindAuth();
  };

  App.bindAuth = function () {
    const root = document.getElementById('app');
    const form = root.querySelector('#auth-form');
    const errBox = root.querySelector('.form-error-box');
    const submitBtn = form ? form.querySelector('button[type="submit"]') : null;
    const setBusy = (busy) => { if (!submitBtn) return; submitBtn.disabled = busy; if (busy) { submitBtn.dataset.label = submitBtn.innerHTML; submitBtn.innerHTML = K.spinnerHtml + ' Working…'; } else if (submitBtn.dataset.label) { submitBtn.innerHTML = submitBtn.dataset.label; } };

    root.querySelectorAll('[data-auth-link]').forEach((btn) => btn.addEventListener('click', () => {
      App.showAuth(btn.dataset.authLink, btn.dataset.authLink === 'reset' ? App.authCtx : {});
    }));

    root.querySelectorAll('[data-auth-action]').forEach((btn) => btn.addEventListener('click', async () => {
      const action = btn.dataset.authAction;
      if (action === 'autofill') {
        const input = form && form.querySelector('#auth-otp');
        if (input) { input.value = App.authCtx.dev_otp || ''; input.focus(); }
        return;
      }
      btn.disabled = true;
      try {
        if (action === 'resend') {
          const res = await K.api('/auth/resend-otp', { method: 'POST', body: { challenge: App.authCtx.challenge } });
          App.showAuth('otp', Object.assign({}, App.authCtx, res));
          K.toast('A new code was sent.');
        } else if (action === 'resend-reset') {
          const res = await K.api('/auth/forgot-password', { method: 'POST', body: { email: App.authCtx.email } });
          App.showAuth('reset', { email: App.authCtx.email, dev_otp: res.dev_otp });
          K.toast('If the account exists, a new code was sent.', 'info');
        }
      } catch (err) {
        K.toast(err.message, 'error');
        btn.disabled = false;
      }
    }));

    root.querySelectorAll('[data-demo-index]').forEach((btn) => btn.addEventListener('click', async () => {
      const demo = (boot.demo || [])[Number(btn.dataset.demoIndex)];
      if (!demo) return;
      btn.disabled = true;
      try {
        const res = await K.api('/auth/login', { method: 'POST', body: { email: demo.email, password: demo.password } });
        if (res.requires_2fa) App.showAuth('otp', { challenge: res.challenge, email: demo.email, method: res.method, dev_otp: res.dev_otp });
        else await App.afterLogin(res.user);
      } catch (err) {
        K.toast(err.message, 'error');
        btn.disabled = false;
      }
    }));

    root.querySelectorAll('.js-lang').forEach((sel) => sel.addEventListener('change', () => App.setLanguage(sel.value)));

    if (!form) return;
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      if (errBox) errBox.hidden = true;
      const value = (name) => { const el = form.elements[name]; return el ? String(el.value || '').trim() : ''; };
      setBusy(true);
      try {
        if (App.authMode === 'signin') {
          const email = value('email');
          const password = String(form.elements.password.value || '');
          if (!email || !password) throw new Error('Enter your email and password.');
          const res = await K.api('/auth/login', { method: 'POST', body: { email, password } });
          if (res.requires_2fa) { App.showAuth('otp', { challenge: res.challenge, email, method: res.method, dev_otp: res.dev_otp }); return; }
          await App.afterLogin(res.user);
        } else if (App.authMode === 'signup') {
          const name = value('name');
          const email = value('email');
          const password = String(form.elements.password.value || '');
          const confirm = String(form.elements.confirm.value || '');
          if (password !== confirm) throw new Error('The two passwords do not match.');
          await K.api('/auth/register', { method: 'POST', body: { name, email, password } });
          const res = await K.api('/auth/login', { method: 'POST', body: { email, password } });
          if (res.requires_2fa) { App.showAuth('otp', { challenge: res.challenge, email, dev_otp: res.dev_otp }); K.toast('Account created. Check your email for the code.'); return; }
          K.toast('Account created.');
          await App.afterLogin(res.user);
        } else if (App.authMode === 'otp') {
          const otp = value('otp');
          if (App.authCtx.method === 'totp' ? !otp : !/^\d{6}$/.test(otp)) throw new Error('Enter the 6-digit code.');
          const res = await K.api('/auth/verify-otp', { method: 'POST', body: { challenge: App.authCtx.challenge, otp } });
          await App.afterLogin(res.user);
        } else if (App.authMode === 'forgot') {
          const email = value('email');
          const res = await K.api('/auth/forgot-password', { method: 'POST', body: { email } });
          App.showAuth('reset', { email, dev_otp: res.dev_otp });
          K.toast(res.message || 'If the account exists, a code was sent.', 'info');
        } else if (App.authMode === 'reset') {
          const otp = value('otp');
          const password = String(form.elements.password.value || '');
          const confirm = String(form.elements.confirm.value || '');
          if (password !== confirm) throw new Error('The two passwords do not match.');
          const res = await K.api('/auth/reset-password', { method: 'POST', body: { email: App.authCtx.email, otp, password } });
          K.toast(res.message || 'Password changed.');
          App.showAuth('signin');
        }
      } catch (err) {
        setBusy(false);
        if (errBox) { errBox.hidden = false; errBox.innerHTML = K.formError(err.message); errBox.scrollIntoView({ block: 'nearest', behavior: 'smooth' }); }
        else K.toast(err.message, 'error');
      }
    });
  };

  App.afterLogin = async function (user) {
    const me = await K.api('/auth/me');
    App.applyMe(me);
    window.KAGHAZ_AUTHED = true;
    App._unauthorizedShown = false;
    K.toast('Welcome, ' + user.name + '.');
    App.bootShell();
  };

  // ---------------------------------------------------------------------
  // Shell
  // ---------------------------------------------------------------------
  App.navItem = function (path, icon, key) {
    const isNotif = path === '/notifications';
    return '<a class="nav-item" href="#' + path + '" data-nav="' + path + '">' + K.icon(icon) + '<span class="nav-text">' + K.esc(App.t(key)) + '</span>' + (isNotif ? '<span class="nav-badge js-unread" id="nav-unread" hidden>0</span>' : '') + '</a>';
  };

  App.navHtml = function () {
    const admin = App.user && App.user.role === 'admin';
    let html = '';
    if (admin) {
      html += '<div class="nav-group"><p class="nav-label">' + K.esc(App.t('nav.administration')) + '</p>' +
        App.navItem('/admin/overview', 'dashboard', 'nav.overview') +
        App.navItem('/admin/users', 'users', 'nav.users') +
        App.navItem('/admin/documents', 'files', 'nav.alldocs') +
        App.navItem('/admin/organize', 'folder', 'nav.organize') +
        App.navItem('/admin/settings', 'settings', 'nav.settings') +
        App.navItem('/admin/audit', 'activity', 'nav.audit') +
        App.navItem('/admin/backups', 'database', 'nav.backups') +
        App.navItem('/admin/ediscovery', 'scale', 'nav.ediscovery') + '</div>';
    }
    html += '<div class="nav-group"><p class="nav-label">' + K.esc(App.t('nav.workspace')) + '</p>' +
      App.navItem('/dashboard', 'dashboard', 'nav.dashboard') +
      App.navItem('/documents', 'files', 'nav.documents') +
      App.navItem('/shared', 'share', 'nav.shared') +
      App.navItem('/folders', 'folder', 'nav.folders') +
      App.navItem('/trash', 'trash', 'nav.trash') +
      App.navItem('/notifications', 'bell', 'nav.notifications') + '</div>' +
      '<div class="nav-group"><p class="nav-label">' + K.esc(App.t('nav.account')) + '</p>' + App.navItem('/profile', 'user', 'nav.profile') + App.navItem('/about', 'info', 'nav.about') + '</div>';
    return html;
  };

  App.chromeUserHtml = function () {
    const u = App.user || {};
    return '<div class="sidebar-user-card">' + K.avatar(u.name, u.avatar_color, 'sm') + '<div class="sidebar-user-info"><strong>' + K.esc(u.name || '') + '</strong><span>' + K.esc(u.email || '') + '</span></div><button type="button" class="icon-btn icon-btn-light" id="sidebar-logout" aria-label="' + K.esc(App.t('common.signout')) + '" title="' + K.esc(App.t('common.signout')) + '">' + K.icon('logout') + '</button></div>';
  };

  App.bootShell = function () {
    App.applyDir();
    const t = App.t;
    document.getElementById('app').innerHTML =
      '<div class="app-shell">' +
        '<div class="sidebar-scrim" id="sidebar-scrim"></div>' +
        '<aside class="sidebar" id="sidebar" aria-label="Main navigation">' +
          '<a class="brand brand-light sidebar-brand" href="#' + (App.user.role === 'admin' ? '/admin/overview' : '/dashboard') + '"><span class="brand-mark" aria-hidden="true">' + K.icon('file') + '</span><span class="brand-name">Kaghaz <em>DMS</em></span></a>' +
          '<nav class="sidebar-nav" id="sidebar-nav">' + App.navHtml() + '</nav>' +
          '<div class="sidebar-foot" id="sidebar-foot">' + App.chromeUserHtml() + '</div>' +
        '</aside>' +
        '<div class="main">' +
          '<header class="topbar">' +
            '<button type="button" class="icon-btn mobile-menu-btn" id="mobile-menu-btn" aria-label="Open navigation" aria-controls="sidebar" aria-expanded="false">' + K.icon('menu') + '</button>' +
            '<div class="topbar-title-wrap"><p class="topbar-crumb" id="topbar-crumb">' + K.esc(t('nav.workspace')) + '</p><h1 class="topbar-title" id="topbar-title">' + K.esc(t('nav.dashboard')) + '</h1></div>' +
            '<form class="topbar-search" id="topbar-search" role="search"><span class="topbar-search-icon">' + K.icon('search') + '</span><label class="sr-only" for="topbar-search-input">' + K.esc(t('common.search')) + '</label><input id="topbar-search-input" type="search" placeholder="' + K.esc(t('common.search')) + '" autocomplete="off"></form>' +
            '<div class="topbar-actions">' +
              App.langSelectHtml('topbar-lang') +
              '<button type="button" class="icon-btn topbar-bell" id="topbar-bell" aria-label="' + K.esc(t('nav.notifications')) + '">' + K.icon('bell') + '<span class="notif-dot js-unread" id="topbar-unread" hidden>0</span></button>' +
              '<button type="button" class="topbar-avatar" id="topbar-avatar" aria-label="Open profile" title="' + K.esc(App.t('nav.profile')) + '">' + K.avatar(App.user.name, App.user.avatar_color, 'sm') + '</button>' +
            '</div>' +
          '</header>' +
          '<main class="page" id="page" tabindex="-1"></main>' +
        '</div>' +
      '</div>';

    const root = document.getElementById('app');
    root.querySelector('#topbar-search').addEventListener('submit', (e) => {
      e.preventDefault();
      const q = root.querySelector('#topbar-search-input').value.trim();
      App.navigate('/documents' + (q ? '?q=' + encodeURIComponent(q) : ''));
    });
    root.querySelector('#topbar-bell').addEventListener('click', () => App.navigate('/notifications'));
    root.querySelector('#topbar-avatar').addEventListener('click', () => App.navigate('/profile'));
    root.querySelector('#sidebar-nav').addEventListener('click', (e) => { if (e.target.closest('.nav-item')) App.closeSidebar(); });
    root.querySelector('#sidebar-foot').addEventListener('click', (e) => { if (e.target.closest('#sidebar-logout')) App.logout(); });
    root.querySelectorAll('.js-lang').forEach((sel) => sel.addEventListener('change', () => App.setLanguage(sel.value, { persist: true })));
    root.querySelector('#mobile-menu-btn').addEventListener('click', () => App.toggleSidebar());
    root.querySelector('#sidebar-scrim').addEventListener('click', () => App.closeSidebar());

    App.updateBadges();
    App.startTimers();
    const fallback = App.user.role === 'admin' ? '/admin/overview' : '/dashboard';
    if (!location.hash || location.hash === '#' || location.hash === '#/') {
      history.replaceState(null, '', location.pathname + '#' + fallback);
    }
    App.refreshMeta(true).catch(() => {});
    App.renderRoute();
  };

  App.updateChrome = function () {
    const nav = document.getElementById('sidebar-nav');
    if (nav) nav.innerHTML = App.navHtml();
    const foot = document.getElementById('sidebar-foot');
    if (foot) foot.innerHTML = App.chromeUserHtml();
    const avatar = document.getElementById('topbar-avatar');
    if (avatar && App.user) { avatar.innerHTML = K.avatar(App.user.name, App.user.avatar_color, 'sm'); avatar.title = App.t('nav.profile'); }
    document.querySelectorAll('.js-lang').forEach((sel) => { sel.value = App.lang; });
    App.applyDir();
    App.updateBadges();
    App.refreshMeta(true).catch(() => {});
  };

  App.toggleSidebar = function (open) {
    const sidebar = document.getElementById('sidebar');
    const scrim = document.getElementById('sidebar-scrim');
    const btn = document.getElementById('mobile-menu-btn');
    if (!sidebar) return;
    const next = open === undefined ? !sidebar.classList.contains('open') : open;
    sidebar.classList.toggle('open', next);
    if (scrim) scrim.classList.toggle('open', next);
    if (btn) btn.setAttribute('aria-expanded', next ? 'true' : 'false');
  };
  App.closeSidebar = function () { App.toggleSidebar(false); };

  App.navigate = function (path) {
    const target = '#' + path;
    if (location.hash === target) App.renderRoute();
    else location.hash = target;
  };

  App.refreshMeta = async function (force) {
    if (App.metaCache && !force) return App.metaCache;
    const meta = await K.api('/meta');
    App.metaCache = meta;
    if (meta.unread !== undefined) { App.unread = meta.unread; App.updateBadges(); }
    if (meta.storage) App.storage = meta.storage;
    return meta;
  };

  App.softRefresh = K.debounce(function () {
    if (!App.user) return;
    const modalRoot = document.getElementById('modal-root');
    const hasModal = K._modals.length > 0;
    if (hasModal) {
      // Only refresh the page underneath when a detail modal is open.
      App.renderRoute(true);
    } else {
      App.renderRoute();
    }
  }, 120);

  // ---------------------------------------------------------------------
  // Routing
  // ---------------------------------------------------------------------
  App.routes = function () {
    const t = App.t;
    return {
      '/dashboard': { section: 'workspace', title: () => t('nav.dashboard'), render: (page, q) => App.renderDashboard(page, q) },
      '/documents': {
        section: 'workspace', title: () => t('nav.documents'),
        render: (page, q) => Docs.renderList(page, { scope: q.scope === 'folder' ? 'folder' : 'mine', query: q, title: q.scope === 'folder' ? 'Folder' : t('nav.documents') })
      },
      '/shared': { section: 'workspace', title: () => t('nav.shared'), render: (page, q) => Docs.renderList(page, { scope: 'shared', query: q, title: t('nav.shared') }) },
      '/trash': { section: 'workspace', title: () => t('nav.trash'), render: (page, q) => Docs.renderList(page, { scope: 'trash', query: q, title: t('nav.trash') }) },
      '/folders': { section: 'workspace', title: () => t('nav.folders'), render: (page) => Docs.renderFolders(page) },
      '/notifications': { section: 'workspace', title: () => t('nav.notifications'), render: (page) => App.renderNotifications(page) },
      '/profile': { section: 'account', title: () => t('nav.profile'), render: (page) => App.renderProfile(page) },
      '/about': { section: 'account', title: () => t('nav.about'), render: (page) => App.renderAbout(page) },
      '/admin/overview': { section: 'admin', title: () => t('nav.overview'), render: (page) => Admin.renderOverview(page) },
      '/admin/users': { section: 'admin', title: () => t('nav.users'), render: (page, q) => Admin.renderUsers(page, q) },
      '/admin/documents': { section: 'admin', title: () => t('nav.alldocs'), render: (page, q) => Admin.renderDocuments(page, q) },
      '/admin/organize': { section: 'admin', title: () => t('nav.organize'), render: (page) => Admin.renderOrganize(page) },
      '/admin/settings': { section: 'admin', title: () => t('nav.settings'), render: (page) => Admin.renderSettings(page) },
      '/admin/audit': { section: 'admin', title: () => t('nav.audit'), render: (page, q) => Admin.renderAudit(page, q) },
      '/admin/backups': { section: 'admin', title: () => t('nav.backups'), render: (page) => Admin.renderBackups(page) },
      '/admin/ediscovery': { section: 'admin', title: () => t('nav.ediscovery'), render: (page, q) => Admin.renderEdiscovery(page, q) }
    };
  };

  App.renderRoute = function (silent) {
    if (!App.user) return;
    const page = document.getElementById('page');
    if (!page) return;
    App.destroyCharts();
    App.activeReload = null;
    const raw = (location.hash || '').replace(/^#/, '') || (App.user.role === 'admin' ? '/admin/overview' : '/dashboard');
    const parts = raw.split('?');
    const path = parts[0] || '/dashboard';
    const query = {};
    new URLSearchParams(parts[1] || '').forEach((v, k) => { query[k] = v; });
    const routes = App.routes();
    const route = routes[path] || routes['/dashboard'];
    App.route = { path: routes[path] ? path : '/dashboard', query, section: route.section };
    const t = App.t;

    if (route.section === 'admin' && App.user.role !== 'admin') {
      App.setTopbar('Administration', 'Access denied');
      page.innerHTML = '<div class="card card-pad">' + K.empty('lock', 'Administrator access required', 'This area is only available to admin accounts.', '<a class="btn btn-primary" href="#/dashboard">Back to dashboard</a>') + '</div>';
      return;
    }
    const title = typeof route.title === 'function' ? route.title() : route.title;
    const sectionLabel = route.section === 'admin' ? t('nav.administration') : route.section === 'account' ? t('nav.account') : t('nav.workspace');
    App.setTopbar(sectionLabel, title);
    const searchInput = document.getElementById('topbar-search-input');
    if (searchInput) searchInput.value = query.q && App.route.path === '/documents' ? query.q : '';
    document.title = title + ' · ' + ((App.settings && App.settings.site_name) || 'Kaghaz DMS');
    document.querySelectorAll('.nav-item').forEach((item) => {
      const active = item.dataset.nav === App.route.path;
      item.classList.toggle('active', active);
      if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current');
    });
    if (!silent) page.innerHTML = '<div class="route-loading" role="status">' + K.skeleton(4) + '</div>';
    try {
      route.render(page, query);
    } catch (err) {
      console.error(err);
      page.innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Something went wrong', err.message || 'Could not open this page.') + '</div>';
    }
  };

  App.setTopbar = function (crumb, title) {
    const c = document.getElementById('topbar-crumb');
    const t = document.getElementById('topbar-title');
    if (c) c.textContent = crumb;
    if (t) t.textContent = title;
  };

  // ---------------------------------------------------------------------
  // Idle timeout + unread polling
  // ---------------------------------------------------------------------
  App.resetIdle = function () {
    if (!App.user) return;
    clearTimeout(App._timers.idle);
    const minutes = Number((App.settings && App.settings.session_idle_minutes) || 30);
    App._timers.idle = window.setTimeout(() => {
      if (App.user) App.logout('You were signed out after ' + minutes + ' minutes of inactivity.');
    }, Math.max(60000, minutes * 60000) - 500);
  };

  App.startTimers = function () {
    App.stopTimers();
    App.resetIdle();
    if (!App._meTimer) {
      App._meTimer = window.setInterval(async () => {
        if (!App.user || document.hidden) return;
        try {
          const me = await K.api('/auth/me');
          const prevUnread = App.unread;
          App.applyMe(me);
          App.updateBadges();
          if (App.unread > prevUnread) K.toast('You have new notifications.', 'info');
        } catch (err) {
          if (err.status === 401 || err.status === 403) App.handleUnauthorized(err.message);
        }
      }, 30000);
    }
  };

  App.stopTimers = function () {
    clearTimeout(App._timers.idle);
    App._timers.idle = null;
  };

  App.handleUnauthorized = function (message) {
    if (!App.user || App._unauthorizedShown) return;
    App._unauthorizedShown = true;
    K.closeAllModals();
    App.showAuth('signin');
    K.toast(message || 'Your session ended. Please sign in again.', 'error');
  };

  App.logout = async function (message) {
    const hadUser = !!App.user;
    try { if (hadUser) await K.api('/auth/logout', { method: 'POST' }); } catch (e) { /* ignore */ }
    App.user = null;
    App.metaCache = null;
    App.destroyCharts();
    history.replaceState(null, '', location.pathname);
    App.showAuth('signin');
    if (typeof message === 'string' && message) K.toast(message, 'info');
    else if (hadUser) K.toast('Signed out.');
  };

  ['pointerdown', 'keydown', 'wheel', 'touchstart'].forEach((eventName) => {
    document.addEventListener(eventName, () => { if (App.user) App.resetIdle(); }, { passive: true });
  });

  // ---------------------------------------------------------------------
  // Dashboard
  // ---------------------------------------------------------------------
  App.renderDashboard = async function (page, query) {
    const t = App.t;
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">' + K.esc(t('nav.workspace')) + '</p><h1 class="page-title">' + K.esc(t('dash.greeting', { name: (App.user.name || '').split(' ')[0] })) + '</h1><p class="page-sub">' + K.esc(K.fmtDate(new Date().toISOString(), 'long')) + ' · ' + K.esc(t('dash.sub')) + '</p></div>' +
      '<div class="page-actions"><button type="button" class="btn btn-primary" id="dash-upload">' + K.icon('upload') + K.esc(t('common.upload')) + '</button></div></div>' +
      '<div id="dash-body">' + K.skeleton(6) + '</div>';
    const uploadBtn = page.querySelector('#dash-upload');
    if (uploadBtn) uploadBtn.addEventListener('click', () => Docs.openUpload());
    let stats, recent;
    try {
      [stats, recent] = await Promise.all([K.api('/stats/me'), K.api('/documents?scope=mine&per_page=5&sort=updated&include_archived=0')]);
    } catch (err) {
      page.querySelector('#dash-body').innerHTML = '<div class="card card-pad">' + K.empty('alert', 'Could not load your dashboard', err.message) + '</div>';
      return;
    }
    if (App.route.path !== '/dashboard') return;
    const used = Number(stats.storage_used) || 0;
    const limit = Number(stats.storage_limit) || 1;
    const pct = Math.min(100, Math.round((used / limit) * 100));
    const free = Math.max(0, limit - used);
    const recentHtml = recent.items.length ? '<div class="mini-doc-list">' + recent.items.map((doc) => (
      '<button type="button" class="mini-doc" data-doc-id="' + K.esc(doc.id) + '">' + Docs.glyph(doc.extension, true) +
      '<span class="mini-doc-main"><strong>' + K.esc(doc.title) + '</strong><span>' + K.esc(doc.category_name || 'Uncategorized') + ' · ' + K.esc(K.timeAgo(doc.updated_at)) + ' · v' + doc.current_version + '</span></span>' + K.statusPill(doc.status) + '</button>'
    )).join('') + '</div>' : K.empty('files', t('dash.empty_recent'), t('dash.empty_recent_sub'), '<button type="button" class="btn btn-primary" id="dash-empty-upload">' + K.icon('upload') + K.esc(t('dash.upload_first')) + '</button>');

    const statusOrder = ['draft', 'review', 'approved', 'published', 'rejected'];
    const maxStatus = Math.max(1, ...statusOrder.map((s) => Number(stats.by_status[s]) || 0));
    const statusBars = statusOrder.map((s) => {
      const meta = K.statusMeta(s);
      const value = Number(stats.by_status[s]) || 0;
      return '<div class="status-bar-row"><span class="status-bar-label"><span class="dot dot-' + meta.cls + '"></span>' + meta.label + '</span><div class="bar-track"><span class="bar-fill bar-' + meta.cls + '" style="width:' + Math.round((value / maxStatus) * 100) + '%"></span></div><span class="status-bar-value">' + value + '</span></div>';
    }).join('');

    page.querySelector('#dash-body').innerHTML =
      '<div class="stat-grid">' +
        '<a class="stat-card" href="#/documents"><span class="stat-icon tone-green">' + K.icon('files') + '</span><div><p class="stat-label">' + K.esc(t('dash.mydocs')) + '</p><p class="stat-value">' + (Number(stats.mine) || 0) + '</p><p class="stat-note">' + (Number(stats.archived) || 0) + ' archived · ' + (Number(stats.trash) || 0) + ' in trash</p></div><span class="stat-arrow">' + K.icon('arrowRight') + '</span></a>' +
        '<a class="stat-card" href="#/shared"><span class="stat-icon tone-blue">' + K.icon('share') + '</span><div><p class="stat-label">' + K.esc(t('dash.shared')) + '</p><p class="stat-value">' + (Number(stats.shared) || 0) + '</p><p class="stat-note">View and edit permissions</p></div><span class="stat-arrow">' + K.icon('arrowRight') + '</span></a>' +
        '<a class="stat-card" href="#/documents?status=review"><span class="stat-icon tone-amber">' + K.icon('clock') + '</span><div><p class="stat-label">' + K.esc(t('dash.review')) + '</p><p class="stat-value">' + (Number(stats.in_review) || 0) + '</p><p class="stat-note">Waiting for an approver</p></div><span class="stat-arrow">' + K.icon('arrowRight') + '</span></a>' +
        '<div class="stat-card stat-card-static"><span class="stat-icon tone-plum">' + K.icon('harddrive') + '</span><div class="stat-grow"><p class="stat-label">' + K.esc(t('dash.storage')) + '</p><p class="stat-value">' + K.fmtBytes(used) + ' <small>of ' + K.fmtBytes(limit) + '</small></p><div class="progress" role="progressbar" aria-valuenow="' + pct + '" aria-valuemin="0" aria-valuemax="100" aria-label="Storage used"><span style="width:' + pct + '%"></span></div><p class="stat-note">' + pct + '% used · ' + K.esc(t('dash.free_space', { free: K.fmtBytes(free) })) + '</p></div></div>' +
      '</div>' +
      '<div class="dash-grid">' +
        '<section class="card dash-recent"><div class="card-head"><div><h2>Recent documents</h2><p>' + K.esc(t('dash.recent_sub')) + '</p></div><a class="btn btn-ghost btn-sm" href="#/documents">' + K.esc(t('common.view_all')) + ' ' + K.icon('arrowRight') + '</a></div><div class="card-body">' + recentHtml + '</div></section>' +
        '<section class="card dash-side"><div class="card-head"><div><h2>' + K.esc(t('dash.status')) + '</h2><p>' + K.esc(t('dash.status_sub')) + '</p></div></div><div class="card-body"><div class="status-bars">' + statusBars + '</div>' +
          '<div class="tip-box"><span class="tip-icon">' + K.icon('sparkles') + '</span><div><strong>' + K.esc(t('dash.workspace_tip')) + '</strong><p>Check a document out before editing so two people never change the same file at once. Then submit it for review.</p></div></div>' +
          '<button type="button" class="btn btn-secondary btn-block" id="dash-quick-upload">' + K.icon('upload') + K.esc(t('dash.quick_upload')) + '</button></div></section>' +
      '</div>' +
      '<div class="dash-charts">' +
        '<section class="card"><div class="card-head"><div><h2>' + K.esc(t('dash.uploads')) + '</h2><p>' + K.esc(t('dash.uploads_sub')) + '</p></div></div><div class="card-body"><div class="chart-box"><canvas id="dash-uploads" aria-label="Uploads in the last 14 days" role="img"></canvas></div></div></section>' +
        '<section class="card"><div class="card-head"><div><h2>Your workflow</h2><p>Files by approval stage.</p></div></div><div class="card-body"><div class="chart-box chart-box-sm"><canvas id="dash-status" aria-label="Documents by workflow status" role="img"></canvas></div></div></section>' +
      '</div>';

    page.querySelectorAll('[data-doc-id]').forEach((btn) => btn.addEventListener('click', () => Docs.openDetail(btn.dataset.docId)));
    const emptyUpload = page.querySelector('#dash-empty-upload');
    if (emptyUpload) emptyUpload.addEventListener('click', () => Docs.openUpload());
    const quickUpload = page.querySelector('#dash-quick-upload');
    if (quickUpload) quickUpload.addEventListener('click', () => Docs.openUpload());

    const labels = stats.uploads_by_day.labels.map((d) => K.fmtDate(d + 'T12:00:00Z', 'short'));
    App.chart('dash-uploads', {
      type: 'line',
      data: { labels, datasets: [{ label: 'Uploads', data: stats.uploads_by_day.values, borderColor: '#818cf8', backgroundColor: 'rgba(129, 140, 248, 0.18)', fill: true, tension: 0.35, borderWidth: 2.5, pointRadius: 3, pointBackgroundColor: '#0f5132', pointBorderColor: '#fffdf8', pointBorderWidth: 2 }] },
      options: { plugins: { legend: { display: false }, tooltip: { backgroundColor: '#0f172a', padding: 10, displayColors: false } }, scales: { x: { grid: { display: false }, border: { display: false } }, y: { beginAtZero: true, ticks: { precision: 0, stepSize: 1 }, grid: App.chartGrid(), border: { display: false } } } }
    });
    const statusValues = statusOrder.map((s) => Number(stats.by_status[s]) || 0);
    if (statusValues.some((v) => v > 0)) {
      App.chart('dash-status', {
        type: 'doughnut',
        data: { labels: statusOrder.map((s) => K.statusMeta(s).label), datasets: [{ data: statusValues, backgroundColor: ['#94a3b8', '#fbbf24', '#818cf8', '#2dd4bf', '#f87171'], borderColor: '#0f172a', borderWidth: 3, hoverOffset: 4 }] },
        options: { cutout: '66%', plugins: { legend: { position: 'bottom', labels: { boxWidth: 10, boxHeight: 10, usePointStyle: true, pointStyle: 'circle', padding: 14 } }, tooltip: { backgroundColor: '#0f172a', padding: 10 } } }
      });
    } else {
      const canvas = page.querySelector('#dash-status');
      if (canvas && canvas.parentElement) canvas.parentElement.innerHTML = '<div class="chart-fallback">No documents yet. Your workflow chart will appear after the first upload.</div>';
    }
  };

  // ---------------------------------------------------------------------
  // Notifications
  // ---------------------------------------------------------------------
  App.notifIcon = function (type) {
    return ({ share: 'share', approval: 'scale', comment: 'message', expiry: 'clock', version: 'history', system: 'info' })[type] || 'bell';
  };

  App.renderNotifications = async function (page) {
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">' + K.esc(App.t('nav.workspace')) + '</p><h1 class="page-title">Notifications</h1><p class="page-sub">Shares, approvals, comments, and expiry reminders in one place.</p></div><div class="page-actions"><button type="button" class="btn btn-secondary" id="notif-read-all">' + K.icon('check') + 'Mark all as read</button></div></div>' +
      '<div id="notif-body" class="card">' + K.skeleton(5) + '</div>';
    const readAll = page.querySelector('#notif-read-all');
    readAll.addEventListener('click', async () => {
      try { await K.api('/notifications/read-all', { method: 'POST' }); App.unread = 0; App.updateBadges(); K.toast('All notifications marked as read.'); App.renderRoute(); }
      catch (err) { K.toast(err.message, 'error'); }
    });
    const load = async () => {
      let res;
      try { res = await K.api('/notifications'); } catch (err) { page.querySelector('#notif-body').innerHTML = '<div class="card-pad">' + K.empty('alert', 'Could not load notifications', err.message) + '</div>'; return; }
      App.unread = res.unread || 0; App.updateBadges();
      const body = page.querySelector('#notif-body');
      if (!body) return;
      if (!res.items.length) { body.innerHTML = K.empty('bell', 'You are all caught up', 'New shares, approvals, comments, and expiry reminders will appear here.'); return; }
      body.innerHTML = '<div class="notif-list">' + res.items.map((n) => (
        '<div class="notif-item' + (n.read_at ? '' : ' unread') + '" data-notif-id="' + K.esc(n.id) + '" data-link="' + K.esc(n.link || '') + '" role="button" tabindex="0">' +
          '<span class="notif-icon notif-' + K.esc(n.type) + '">' + K.icon(App.notifIcon(n.type)) + '</span>' +
          '<div class="notif-main"><div class="notif-title-row"><strong>' + K.esc(n.title) + '</strong>' + (n.read_at ? '' : '<span class="unread-dot" aria-label="Unread"></span>') + '</div><p>' + K.esc(n.body) + '</p><span class="notif-time">' + K.esc(K.timeAgo(n.created_at)) + '</span></div>' +
          (n.link ? '<span class="notif-open">' + K.icon('chevronRight') + '</span>' : '') +
        '</div>'
      )).join('') + '</div>';
      body.querySelectorAll('.notif-item').forEach((item) => {
        const open = async () => {
          try { await K.api('/notifications/' + item.dataset.notifId + '/read', { method: 'POST' }); App.unread = Math.max(0, App.unread - 1); App.updateBadges(); } catch (e) { /* ignore */ }
          if (item.dataset.link) Docs.openDetail(item.dataset.link); else load();
        };
        item.addEventListener('click', open);
        item.addEventListener('keydown', (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); open(); } });
      });
    };
    load();
  };

  App.renderAbout = async function (page) {
    page.innerHTML = '<div class="muted">Loading about page...</div>';
    let data;
    try {
      const res = await fetch((boot.base || '') + '/api/about', { credentials: 'same-origin', headers: { Accept: 'application/json' } });
      if (!res.ok) throw new Error('Failed to load about data');
      data = await res.json();
    } catch (err) {
      page.innerHTML = '<div class="empty-state"><div class="empty-icon">' + K.icon('info') + '</div><p class="empty-title">About data unavailable</p><p class="empty-sub">' + K.esc(err.message) + '</p></div>';
      return;
    }

    const team = Array.isArray(data.team) ? data.team : [];
    const instructor = data.instructor || { name: '', role: '', color: '#4f46e5', photo: '' };
    const stats = Array.isArray(data.stats) ? data.stats : [];
    const goals = (data.mission && Array.isArray(data.mission.goals)) ? data.mission.goals : [];
    const hero = data.hero || {};
    const mission = data.mission || {};
    const message = data.message || {};

    const stack = Array.isArray(data.stack) ? data.stack : [];
    const photoOrAvatar = (person, imgClass, fallbackColor) => (
      person.photo
        ? '<img class="' + imgClass + '" src="' + K.esc(person.photo) + '" alt="' + K.esc(person.name || '') + '" loading="lazy">'
        : K.avatar(person.name || '?', person.color || fallbackColor, 'lg')
    );
    const secHead = (icon, title, lede) => (
      '<div class="about-sec-head"><span class="about-sec-ico">' + K.icon(icon) + '</span>' +
      '<div><h2 class="about-sec-title">' + K.esc(title) + '</h2>' + (lede ? '<p class="about-lede">' + K.esc(lede) + '</p>' : '') + '</div></div>'
    );
    const heroChips = [
      instructor.course ? ['briefcase', instructor.course] : null,
      instructor.department ? ['scale', instructor.department] : null,
      instructor.semester ? ['clock', 'Semester ' + instructor.semester] : null,
      instructor.academic_year ? ['history', instructor.academic_year] : null
    ].filter(Boolean);

    page.innerHTML =
      '<div class="about-v2">' +
      '<header class="about-hero">' +
        '<p class="about-eyebrow">' + K.icon('sparkles') + 'About the project</p>' +
        '<h1 class="about-hero-title">' + K.esc(hero.title || 'About & Team') + '</h1>' +
        '<p class="about-hero-p">' + K.esc(hero.subtitle || '') + '</p>' +
        (heroChips.length ? '<div class="about-hero-chips">' + heroChips.map((c) => '<span class="about-chip">' + K.icon(c[0]) + K.esc(c[1]) + '</span>').join('') + '</div>' : '') +
      '</header>' +
      '<div class="about-stats">' + stats.map((s) => (
        '<div class="about-stat">' +
          '<div class="about-stat-num"' + (s.fixed ? '' : ' data-count="' + Number(s.value || 0) + '"') + '>' + K.esc(String(s.value ?? '')) + '</div>' +
          '<div class="about-stat-label">' + K.esc(s.label || '') + '</div>' +
        '</div>'
      )).join('') + '</div>' +
      '<section class="about-panel">' +
        secHead('sparkles', mission.title || 'Our mission', mission.lede || '') +
        '<div class="about-mission-grid">' + goals.map((g, i) => (
          '<article class="about-mission-card tone-' + K.esc(g.tone || 'blue') + '">' +
            '<span class="about-mission-num">' + String(i + 1).padStart(2, '0') + '</span>' +
            '<span class="about-mission-icon">' + K.icon(g.icon || 'sparkles') + '</span>' +
            '<h3>' + K.esc(g.title || '') + '</h3>' +
            '<p>' + K.esc(g.text || '') + '</p>' +
          '</article>'
        )).join('') + '</div>' +
      '</section>' +
      '<section class="about-panel">' +
        secHead('check', 'What you can do', 'The main tools in this workspace.') +
        '<div class="about-feature-grid">' + (data.features || []).map((x) => (
          '<article class="about-feature"><span class="about-sec-ico">' + K.icon(x.icon) + '</span><div><h3>' + K.esc(x.title) + '</h3><p>' + K.esc(x.text) + '</p></div></article>'
        )).join('') + '</div>' +
      '</section>' +
      '<section class="about-panel">' +
        secHead('history', 'How a document moves', 'Every document follows a clear approval path.') +
        '<ol class="about-flow">' + (data.workflow || []).map((x, i) => (
          '<li><span>' + (i + 1) + '</span><h3>' + K.esc(x.title) + '</h3><p>' + K.esc(x.text) + '</p></li>'
        )).join('') + '</ol>' +
      '</section>' +
      '<section class="about-panel about-instructor">' +
        secHead('user', 'Instructor', 'Project guided and evaluated under the supervision of our course instructor.') +
        '<div class="about-instructor-card">' +
          '<div class="about-instructor-pic about-person-trigger" data-about-person="instructor" role="button" tabindex="0" aria-label="View picture and details for ' + K.esc(instructor.name || '') + '">' + photoOrAvatar(instructor, 'about-photo-img', '#4f46e5') + '</div>' +
          '<div class="about-instructor-body">' +
            '<h3 class="about-instructor-name">' + K.esc(instructor.name || '') + '</h3>' +
            '<p class="about-role-chip">' + K.esc(instructor.role || 'Instructor') + '</p>' +
            '<p class="about-lede about-instructor-meta">' + K.esc([instructor.department, instructor.course].filter(Boolean).join(' · ')) + '</p>' +
            '<button type="button" class="btn btn-secondary btn-sm" data-about-person="instructor">' + K.icon('eye') + 'View details</button>' +
          '</div>' +
        '</div>' +
      '</section>' +
      '<section class="about-panel about-team-section">' +
        secHead('users', 'Team members', 'The students who designed, built and tested ' + (data.project && data.project.name ? data.project.name : 'this project') + '.') +
        '<div class="about-team-grid">' + team.map((m, i) => (
          '<article class="about-team-card about-person-trigger' + (/lead/i.test(m.role || '') ? ' is-lead' : '') + '" style="--c:' + K.esc(m.color || '#6366f1') + '" data-about-person="team:' + i + '" role="button" tabindex="0" aria-label="View picture and details for ' + K.esc(m.name || '') + '">' +
            '<div class="about-team-av">' + photoOrAvatar(m, 'about-team-photo', '#6366f1') + '</div>' +
            '<h3 class="about-team-name">' + K.esc(m.name || '') + '</h3>' +
            '<span class="about-team-role">' + (/lead/i.test(m.role || '') ? K.icon('sparkles') : '') + K.esc(m.role || '') + '</span>' +
            '<span class="about-team-roll">' + K.esc(m.roll || '') + '</span>' +
          '</article>'
        )).join('') + '</div>' +
      '</section>' +
      (stack.length ? '<section class="about-panel">' + secHead('database', 'Built with', 'Technology and security choices behind the workspace.') +
        '<div class="about-stack">' + stack.map((t) => '<span class="about-chip">' + K.esc(t) + '</span>').join('') + '</div></section>' : '') +
      '<section class="about-message">' +
        '<h2 class="about-message-title">' + K.esc(message.title || 'Our message') + '</h2>' +
        '<p>' + K.esc(message.body || '') + '</p>' +
        '<p class="about-message-by">— The ' + K.esc(data.project && data.project.name ? data.project.name : 'project') + ' team</p>' +
      '</section>' +
      '</div>';

    const reduced = window.matchMedia && window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    page.querySelectorAll('[data-count]').forEach((el, i) => {
      const target = Number(el.dataset.count || 0);
      if (reduced) { el.textContent = String(target); return; }
      const duration = 1100 + i * 80;
      let startTime = 0;
      const step = (ts) => {
        if (!startTime) startTime = ts;
        const progress = Math.min((ts - startTime) / duration, 1);
        const eased = 1 - Math.pow(1 - progress, 3.5);
        el.textContent = String(Math.round(target * eased));
        if (progress < 1) requestAnimationFrame(step);
      };
      requestAnimationFrame(step);
    });

    const openPerson = (person, rows) => {
      const avatar = K.avatar(person.name || '?', person.color || '#4f46e5', 'lg');
      const pic = person.photo
        ? '<img class="about-detail-photo-img" src="' + K.esc(person.photo) + '" alt="' + K.esc(person.name || '') + '">'
        : avatar;
      const modal = K.modal({
        title: person.name || '',
        subtitle: person.role || '',
        size: 'sm',
        body: '<div class="about-detail">' +
          '<div class="about-detail-pic">' + pic + '</div>' +
          '<div class="about-detail-rows">' + rows.map((r) => (
            '<div class="about-detail-row"><span>' + K.esc(r[0]) + '</span><strong>' + K.esc(r[1]) + '</strong></div>'
          )).join('') + '</div>' +
          '</div>'
      });
      const img = modal.body.querySelector('.about-detail-photo-img');
      if (img) img.addEventListener('error', () => { img.insertAdjacentHTML('afterend', avatar); img.remove(); });
    };
    const commonRows = [
      ['Department', instructor.department || ''],
      ['Course', instructor.course || ''],
      ['Semester', String(instructor.semester || '')],
      ['Academic year', String(instructor.academic_year || '')]
    ];
    page.querySelectorAll('[data-about-person]').forEach((el) => {
      const open = () => {
        const key = el.dataset.aboutPerson;
        if (key === 'instructor') openPerson(instructor, [['Role', instructor.role || '']].concat(commonRows));
        else {
          const m = team[Number(key.split(':')[1])];
          if (m) openPerson(m, [['Role', m.role || ''], ['Roll number', m.roll || '']].concat(commonRows));
        }
      };
      el.addEventListener('click', open);
      el.addEventListener('keydown', (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); open(); } });
    });
  };
  // ---------------------------------------------------------------------
  // Profile & security
  // ---------------------------------------------------------------------
  App.renderProfile = function (page) {
    const u = App.user;
    const tzList = TIMEZONES.includes(u.timezone) ? TIMEZONES : [u.timezone].concat(TIMEZONES);
    const forced = !!(App.settings && App.settings.force_2fa);
    const twofaChecked = forced || u.twofa_enabled;
    const languages = boot.languages || { en: 'English' };
    page.innerHTML =
      '<div class="page-head"><div><p class="eyebrow">' + K.esc(App.t('nav.account')) + '</p><h1 class="page-title">Profile &amp; security</h1><p class="page-sub">Manage how you appear, how you sign in, and what happens to your data.</p></div></div>' +
      '<div class="profile-grid">' +
        '<section class="card card-pad"><div class="profile-card-head"><div class="profile-identity">' + K.avatar(u.name, u.avatar_color, 'lg') + '<div><h2>' + K.esc(u.name) + '</h2><p>' + K.esc(u.email) + ' · ' + K.rolePill(u.role) + '</p></div></div></div>' +
          '<form id="profile-form" class="form-grid" novalidate>' +
            '<div class="form-grid two"><div class="field"><label for="profile-name">Full name</label><input id="profile-name" name="name" value="' + K.esc(u.name) + '" required maxlength="80" autocomplete="name"></div>' +
            '<div class="field"><label for="profile-email">Email address</label><input id="profile-email" value="' + K.esc(u.email) + '" disabled><span class="field-hint">Ask an admin to change the email on your account.</span></div></div>' +
            '<div class="form-grid two"><div class="field"><label for="profile-timezone">Timezone</label><select id="profile-timezone" name="timezone">' + tzList.map((tz) => '<option value="' + K.esc(tz) + '"' + (tz === u.timezone ? ' selected' : '') + '>' + K.esc(tz) + '</option>').join('') + '</select><span class="field-hint">Dates and reminders use this timezone for display.</span></div>' +
            '<div class="field"><label for="profile-language">Language</label><select id="profile-language" name="language">' + Object.keys(languages).map((code) => '<option value="' + code + '"' + (code === App.lang ? ' selected' : '') + '>' + K.esc(languages[code]) + '</option>').join('') + '</select><span class="field-hint">Urdu and Arabic switch the layout to right-to-left.</span></div></div>' +
            '<div class="toggle-row"><div><strong>Two-factor authentication</strong><p>' + (u.totp_enabled ? 'A code from your authenticator app is requested at every sign-in.' : forced ? 'Required by your administrator. A 6-digit email code is requested at every sign-in.' : 'Ask for a 6-digit email code at every sign-in.') + '</p></div><label class="switch"><input type="checkbox" id="profile-twofa" name="twofa_enabled"' + (twofaChecked ? ' checked' : '') + (forced || u.totp_enabled ? ' disabled' : '') + '><span class="switch-track" aria-hidden="true"></span><span class="sr-only">Two-factor authentication</span></label></div>' +
            '<div class="form-error-box" hidden></div><div class="form-actions"><button type="submit" class="btn btn-primary">' + K.icon('check') + 'Save profile</button></div>' +
          '</form>' +
        '</section>' +
        '<div class="profile-side">' +
          '<section class="card card-pad"><div class="card-head-inline"><span class="section-icon">' + K.icon('shield') + '</span><div><h2>Authenticator app</h2><p>' +
            (u.totp_enabled ? 'On. ' + Number(u.backup_codes_left) + ' backup code(s) left.' : 'Use Google Authenticator, Microsoft Authenticator or a similar app instead of email codes.') +
            '</p></div></div><div class="form-actions"><button type="button" class="btn btn-secondary" id="totp-button">' + (u.totp_enabled ? 'Remove app' : 'Set up app') + '</button></div></section>' +
          '<section class="card card-pad"><div class="card-head-inline"><span class="section-icon">' + K.icon('key') + '</span><div><h2>Change password</h2><p>Use at least 8 characters with a letter and a number. Other sessions are signed out.</p></div></div>' +
            '<form id="password-form" class="form-grid" novalidate><div class="field"><label for="pw-current">Current password</label><input id="pw-current" name="current_password" type="password" autocomplete="current-password" required></div>' +
            '<div class="form-grid two"><div class="field"><label for="pw-new">New password</label><input id="pw-new" name="new_password" type="password" autocomplete="new-password" required placeholder="8+ chars, letter & number"></div><div class="field"><label for="pw-confirm">Confirm new password</label><input id="pw-confirm" name="confirm" type="password" autocomplete="new-password" required></div></div>' +
            '<div class="form-error-box" hidden></div><div class="form-actions"><button type="submit" class="btn btn-secondary">' + K.icon('lock') + 'Update password</button></div></form>' +
          '</section>' +
          '<section class="card card-pad"><div class="card-head-inline"><span class="section-icon tone-amber">' + K.icon('shield') + '</span><div><h2>Data &amp; privacy</h2><p>Export your data or close your account. These rights support GDPR-style requests.</p></div></div>' +
            '<div class="privacy-actions"><div class="privacy-row"><div><strong>Export my data</strong><p>Download a ZIP with your profile, documents, versions, comments, and activity.</p></div><button type="button" class="btn btn-secondary btn-sm" id="export-data">' + K.icon('download') + 'Export ZIP</button></div>' +
            '<div class="privacy-row danger-row"><div><strong>Delete my account</strong><p>Permanently removes your account and documents you own. Documents under legal hold block this.</p></div><button type="button" class="btn btn-danger-ghost btn-sm" id="delete-account">' + K.icon('trash') + 'Delete account</button></div></div>' +
            '<div class="meta-note"><span>' + K.icon('info') + '</span> Storage: <strong>' + K.fmtBytes(App.storage ? App.storage.used : 0) + '</strong> of ' + K.fmtBytes(App.storage ? App.storage.limit : 0) + ' used · Account created ' + K.esc(K.fmtDate(u.created_at, 'date')) + '</div>' +
          '</section>' +
        '</div>' +
      '</div>';

    page.querySelector('#totp-button').addEventListener('click', () => (u.totp_enabled ? App.openTotpRemove() : App.openTotpSetup()));

    const profileForm = page.querySelector('#profile-form');
    profileForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = profileForm.querySelector('.form-error-box');
      errBox.hidden = true;
      const btn = profileForm.querySelector('button[type="submit"]');
      btn.disabled = true;
      try {
        const body = {
          name: profileForm.elements.name.value.trim(),
          timezone: profileForm.elements.timezone.value,
          language: profileForm.elements.language.value
        };
        if (!profileForm.elements.twofa_enabled.disabled) body.twofa_enabled = profileForm.elements.twofa_enabled.checked;
        const res = await K.api('/profile', { method: 'PUT', body });
        App.user = Object.assign({}, App.user, res.user);
        App.lang = res.user.language || App.lang;
        localStorage.setItem('kaghaz_lang', App.lang);
        if (res.user.twofa_enabled !== undefined) App.user.twofa_enabled = res.user.twofa_enabled;
        await App.refreshMe();
        App.updateChrome();
        K.toast('Profile saved.');
        App.renderRoute();
      } catch (err) {
        btn.disabled = false;
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message);
      }
    });

    const pwForm = page.querySelector('#password-form');
    pwForm.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = pwForm.querySelector('.form-error-box');
      errBox.hidden = true;
      const current = pwForm.elements.current_password.value;
      const next = pwForm.elements.new_password.value;
      const confirm = pwForm.elements.confirm.value;
      try {
        if (next !== confirm) throw new Error('The two new passwords do not match.');
        const btn = pwForm.querySelector('button[type="submit"]'); btn.disabled = true;
        const res = await K.api('/profile/password', { method: 'POST', body: { current_password: current, new_password: next } });
        pwForm.reset(); btn.disabled = false;
        K.toast(res.message || 'Password changed.');
      } catch (err) {
        errBox.hidden = false; errBox.innerHTML = K.formError(err.message);
      }
    });

    page.querySelector('#export-data').addEventListener('click', () => { K.download('/profile/export'); K.toast('Your data export is downloading.', 'info'); });

    page.querySelector('#delete-account').addEventListener('click', () => {
      const modal = K.modal({
        title: 'Delete your account?',
        subtitle: 'This cannot be undone.',
        size: 'sm',
        body: '<form id="delete-account-form" class="form-grid" novalidate>' + K.formError('Your profile, owned documents, versions, comments, and shares will be permanently deleted. Audit entries stay for compliance.') +
          '<div class="field"><label for="delete-password">Current password</label><input id="delete-password" name="password" type="password" autocomplete="current-password" required></div>' +
          '<div class="field"><label for="delete-confirm">Type DELETE to confirm</label><input id="delete-confirm" name="confirm" type="text" autocomplete="off" required placeholder="DELETE"></div>' +
          '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="button" class="btn btn-secondary" data-cancel-delete>Cancel</button><button type="submit" class="btn btn-danger">' + K.icon('trash') + 'Delete my account</button></div></form>'
      });
      modal.body.querySelector('[data-cancel-delete]').addEventListener('click', modal.close);
      modal.body.querySelector('#delete-account-form').addEventListener('submit', async (e) => {
        e.preventDefault();
        const f = e.target;
        const errBox = f.querySelector('.form-error-box');
        if (f.elements.confirm.value.trim().toUpperCase() !== 'DELETE') { errBox.hidden = false; errBox.innerHTML = K.formError('Type DELETE exactly to confirm.'); return; }
        try {
          const res = await K.api('/profile', { method: 'DELETE', body: { password: f.elements.password.value } });
          modal.close(); K.closeAllModals();
          App.user = null; window.KAGHAZ_AUTHED = false; App.stopTimers(); App.metaCache = null;
          history.replaceState(null, '', location.pathname);
          App.showAuth('signin'); K.toast(res.message || 'Your account was deleted.');
        } catch (err) { errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
      });
    });
  };

  function totpModalForm(title, subtitle, fields, submitLabel, onSubmit) {
    const modal = K.modal({ title, subtitle, size: 'sm', body: '<form class="form-grid" novalidate>' + fields +
      '<div class="form-error-box" hidden></div><div class="modal-actions"><button type="submit" class="btn btn-primary">' + K.esc(submitLabel) + '</button></div></form>' });
    const form = modal.body.querySelector('form');
    form.addEventListener('submit', async (e) => {
      e.preventDefault();
      const errBox = form.querySelector('.form-error-box');
      const btn = form.querySelector('button[type="submit"]');
      errBox.hidden = true; btn.disabled = true;
      try { await onSubmit(form, modal); }
      catch (err) { btn.disabled = false; errBox.hidden = false; errBox.innerHTML = K.formError(err.message); }
    });
    return modal;
  }

  const passwordField = '<div class="field"><label for="totp-password">Current password</label><input id="totp-password" name="password" type="password" autocomplete="current-password" required autofocus></div>';

  App.openTotpSetup = function () {
    totpModalForm('Set up authenticator app', 'Confirm your password first.', passwordField, 'Continue', async (form, modal) => {
      const res = await K.api('/profile/totp/setup', { method: 'POST', body: { password: form.elements.password.value } });
      modal.close();
      const qr = window.qrcode(0, 'M');
      qr.addData(res.uri);
      qr.make();
      totpModalForm('Scan this QR code', 'Then enter the 6-digit code the app shows.',
        '<img alt="QR code for your authenticator app" src="' + qr.createDataURL(4, 16) + '" style="display:block;margin:0 auto;max-width:100%">' +
        '<p class="field-hint" style="text-align:center">Cannot scan? Enter this key in the app:<br><code dir="ltr" style="word-break:break-all">' + K.esc(res.secret) + '</code></p>' +
        '<div class="field"><label for="totp-code">6-digit code</label><input id="totp-code" name="code" class="otp-input" type="text" inputmode="numeric" maxlength="6" autocomplete="one-time-code" required autofocus></div>',
        'Turn on', async (codeForm, qrModal) => {
          const done = await K.api('/profile/totp/enable', { method: 'POST', body: { code: codeForm.elements.code.value.trim() } });
          qrModal.close();
          await App.refreshMe();
          App.renderRoute();
          const codesModal = K.modal({ title: 'Save your backup codes', subtitle: 'Each works once if you lose your phone. They are shown only now.', size: 'sm',
            body: '<pre dir="ltr" style="text-align:center;font-size:1.05rem;line-height:1.8">' + done.backup_codes.map((c) => K.esc(c)).join('\n') + '</pre>' +
              '<div class="modal-actions"><button type="button" class="btn btn-primary" data-codes-done>I have saved them</button></div>' });
          codesModal.body.querySelector('[data-codes-done]').addEventListener('click', codesModal.close);
        });
    });
  };

  App.openTotpRemove = function () {
    totpModalForm('Remove authenticator app', 'Email codes will be used again.',
      passwordField + '<div class="field"><label for="totp-code">Authenticator or backup code</label><input id="totp-code" name="code" type="text" maxlength="11" autocomplete="one-time-code" required></div>',
      'Remove app', async (form, modal) => {
        const res = await K.api('/profile/totp/disable', { method: 'POST', body: { password: form.elements.password.value, code: form.elements.code.value.trim() } });
        modal.close();
        await App.refreshMe();
        App.renderRoute();
        K.toast(res.message);
      });
  };

  App.refreshMe = async function () {
    const me = await K.api('/auth/me');
    App.applyMe(me);
    return me;
  };

  App.init = async function () {
    const savedLang = localStorage.getItem('kaghaz_lang');
    const navLang = (navigator.language || 'en').slice(0, 2);
    App.lang = savedLang && I18N[savedLang] ? savedLang : (I18N[navLang] || (navLang === 'zh' ? 'zh' : 'en'));
    if (navLang === 'zh') App.lang = savedLang && I18N[savedLang] ? savedLang : 'zh';
    App.applyDir();
    window.addEventListener('hashchange', () => { if (App.user) App.renderRoute(); });
    window.addEventListener('kaghaz:unauthorized', (e) => { if (App.user) App.handleUnauthorized(e.detail && e.detail.message); });
    try {
      const me = await K.api('/auth/me');
      App.applyMe(me);
      window.KAGHAZ_AUTHED = true;
      App.bootShell();
    } catch (err) {
      App.showAuth('signin');
    }
  };

  if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', () => App.init());
  else App.init();
})();


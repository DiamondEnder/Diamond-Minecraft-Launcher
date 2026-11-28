import zipfile, sys
p = r'D:\wdsj\Diamond_Minecraft_Launcher\deploy\DiamondServer-deploy\DiamondServer.jar'
z = zipfile.ZipFile(p)
name = 'BOOT-INF/classes/application.yml'
data = z.read(name).decode('utf-8')
ok_user = '${APP_ADMIN_USERNAME:root}' in data
ok_pass = '${APP_ADMIN_PASSWORD:change-me-please}' in data
print('env-override user=', ok_user, 'pass=', ok_pass)
print('jar size=', round(len(open(p,'rb').read())/1024/1024, 2), 'MB')

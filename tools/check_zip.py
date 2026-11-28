import os
p = r'D:\wdsj\Diamond_Minecraft_Launcher\deploy\DiamondServer-deploy.zip'
if os.path.exists(p):
    print('zip exists, size=%.1f MB' % (os.path.getsize(p)/1048576))
    import zipfile
    z = zipfile.ZipFile(p)
    names = z.namelist()
    print('entries=%d' % len(names))
    for key in ['DiamondServer.jar', 'start.bat', 'README']:
        hit = [n for n in names if key in n]
        print(key, '->', hit[:3])
    html = [n for n in names if n.startswith('DiamondServer-deploy/html/') and n.count('/')==2]
    print('html top entries:', html)
else:
    print('zip NOT exists')

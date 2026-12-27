"""Services de développement isolés. Exécuter depuis la racine du backend."""
import json, os, secrets, signal, socket, subprocess, sys, time
from pathlib import Path

os.umask(0o077)
ops=Path(__file__).resolve().parent
root=ops.parent
work=root/'.matcho-local'/'infra'
brew=Path(subprocess.check_output(['brew','--prefix'],text=True).strip())/'opt'
work.mkdir(parents=True,exist_ok=True)
os.chdir(work)
def secret(name):
    file=work/name
    if not file.exists():
        with file.open('x') as out:
            out.write(secrets.token_hex(24))
    return file.read_text().strip()

password=secret('broker.secret')
if sys.argv[1:] in (['backend'],['check']):
    os.chdir(root)
    os.environ['MATCHO_BROKER_PASSWORD']=password
    if sys.argv[1]=='backend':
        with socket.socket() as check:
            if check.connect_ex(('127.0.0.1',8081))==0:
                sys.exit('Le backend 8081 est déjà actif. Arrêter cette instance avant de changer de profil.')
        os.environ['SPRING_PROFILES_ACTIVE']='localinfra'
        os.execv('./gradlew',['./gradlew','--offline','bootRun'])
    os.environ['MATCHO_INFRA_CHECK']='yes'
    os.execv('./gradlew',['./gradlew','--offline','test','--tests','*InfraSmokeTest','--rerun-tasks'])
if len(sys.argv)>1:
    sys.exit('Usage: python3 ops/local.py [backend|check]')

for port in [18081,16389,15683,25683,14369,19090,13000]:
    with socket.socket() as probe:
        probe.bind(('127.0.0.1',port))

Path('rabbitmq.conf').write_text(f"""listeners.tcp.1 = 127.0.0.1:15683
distribution.listener.interface = 127.0.0.1
default_user = matcho
default_pass = {password}
log.console.level = warning
""")
Path('plugins').write_text('[].\n')
Path('env.conf').touch()
for folder in ['logs','dashboards','provisioning/plugins','provisioning/alerting','provisioning/notifiers','provisioning/datasources','provisioning/dashboards','grafana','plugins-grafana']:
    Path(folder).mkdir(parents=True,exist_ok=True)
Path('provisioning/datasources/matcho.yaml').write_text("""apiVersion: 1
datasources:
  - name: Matcho
    uid: matcho
    type: prometheus
    access: proxy
    url: http://127.0.0.1:19090
    isDefault: true
""")
Path('provisioning/dashboards/matcho.yaml').write_text(f"""apiVersion: 1
providers:
  - name: Matcho
    type: file
    options:
      path: {work}/dashboards
""")
panels=[
    ('Débit HTTP','sum(rate(http_server_requests_seconds_count[1m]))','reqps'),
    ('Délai HTTP p95','histogram_quantile(0.95,sum by (le)(rate(http_server_requests_seconds_bucket[1m])))','s'),
    ('Erreurs serveur','sum(rate(http_server_requests_seconds_count{status=~"5.."}[1m])) or vector(0)','reqps'),
    ('Attente de connexion SQL','hikaricp_connections_pending','short'),
    ('Mémoire JVM','sum(jvm_memory_used_bytes{area="heap"})','bytes'),
    ('Signaux interserveurs perdus','sum(increase(matcho_relay_dropped_total[5m])) or vector(0)','short')]
Path('dashboards/matcho.json').write_text(json.dumps(dict(uid='matcho',title='Matcho',schemaVersion=39,
    refresh='10s',panels=[dict(id=i+1,title=t,type='timeseries',gridPos=dict(x=i%2*12,y=i//2*8,w=12,h=8),
        datasource=dict(type='prometheus',uid='matcho'),targets=[dict(expr=q,refId='A')],
        fieldConfig=dict(defaults=dict(unit=u),overrides=[])) for i,(t,q,u) in enumerate(panels)])))

children=[]
def launch(name,cmd,**env):
    with open('logs/'+name+'.log','w') as log:
        children.append((name,subprocess.Popen(cmd,stdout=log,stderr=log,start_new_session=True,
            env={**os.environ,**env})))

signal.signal(signal.SIGTERM,lambda *_:sys.exit(0))
try:
    launch('valkey',[brew/'valkey/bin/valkey-server','--bind','127.0.0.1','--port','16389',
        '--save','','--appendonly','no','--maxmemory','32mb','--maxmemory-policy','allkeys-lru'])
    launch('rabbit',[brew/'rabbitmq/sbin/rabbitmq-server'],RABBITMQ_NODENAME='matcho@localhost',
        RABBITMQ_CONFIG_FILE=str(work/'rabbitmq.conf'),RABBITMQ_CONF_ENV_FILE=str(work/'env.conf'),
        RABBITMQ_ENABLED_PLUGINS_FILE=str(work/'plugins'),RABBITMQ_DIST_PORT='25683',
        RABBITMQ_MNESIA_BASE=str(work/'rabbit'),RABBITMQ_LOG_BASE=str(work/'logs'),
        RABBITMQ_SERVER_ADDITIONAL_ERL_ARGS='+S 2:2',ERL_EPMD_ADDRESS='127.0.0.1',ERL_EPMD_PORT='14369',
        HOME=str(work))
    launch('nginx',[brew/'nginx/bin/nginx','-p',str(work)+'/', '-c',ops/'nginx.conf','-g','daemon off;'])
    launch('prometheus',[brew/'prometheus/bin/prometheus','--config.file='+str(ops/'prometheus.yml'),
        '--web.listen-address=127.0.0.1:19090','--storage.tsdb.path=metrics','--storage.tsdb.retention.time=2d',
        '--storage.tsdb.retention.size=256MB'])
    launch('grafana',[brew/'grafana/bin/grafana','server','--homepath',brew/'grafana/share/grafana'],
        GF_SERVER_HTTP_ADDR='127.0.0.1',GF_SERVER_HTTP_PORT='13000',GF_SECURITY_ADMIN_PASSWORD=secret('grafana.secret'),
        GF_ANALYTICS_REPORTING_ENABLED='false',GF_ANALYTICS_CHECK_FOR_UPDATES='false',GF_ANALYTICS_CHECK_FOR_PLUGIN_UPDATES='false',
        GF_PLUGINS_PREINSTALL_DISABLED='true',GF_PATHS_DATA=str(work/'grafana'),GF_PATHS_LOGS=str(work/'logs'),
        GF_PATHS_PLUGINS=str(work/'plugins-grafana'),GF_PATHS_PROVISIONING=str(work/'provisioning'))
    while True:
        time.sleep(2)
        for name,proc in children:
            if proc.poll() is not None:
                sys.exit(name+' arrêté, voir .matcho-local/infra/logs')
except KeyboardInterrupt:
    pass
finally:
    for name,proc in reversed(children):
        if proc.poll() is None:
            os.killpg(proc.pid,signal.SIGTERM)
    for name,proc in children:
        try: proc.wait(timeout=10)
        except subprocess.TimeoutExpired: os.killpg(proc.pid,signal.SIGKILL)
    # Le démon Erlang dédié refuse de s'arrêter tant qu'un nœud y est enregistré.
    subprocess.run([brew/'erlang/bin/epmd','-port','14369','-kill'],timeout=5,check=False)

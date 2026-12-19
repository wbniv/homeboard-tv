import json
from pathlib import Path
import unittest
from cleanup.inventory import parse_packages
from cleanup.core import Refused, way_back

FIXTURE=json.loads((Path(__file__).parent/'fixtures/core.json').read_text())

DUMP='''Packages:
  Package [org.example.promotions] (abc):
    userId=10012
    versionCode=3 minSdk=24
    User 0: installed=true hidden=false enabled=0
  Package [net.biohack.homeboard.debug] (def):
    appId=10013
    versionCode=69 minSdk=26
    User 0: installed=true hidden=false enabled=1
'''
LIST='package:org.example.promotions\npackage:net.biohack.homeboard.debug'
class InventoryTest(unittest.TestCase):
    def test_exact_states_and_unknown_dependencies(self):
        value=parse_packages(LIST,DUMP)
        self.assertEqual(value['org.example.promotions']['enabled'],0)
        self.assertEqual(value['net.biohack.homeboard.debug']['uid'],10013)
        self.assertFalse(value['org.example.promotions']['dependencies_verified'])
    def test_missing_state_version_user_or_package_refused(self):
        for text in [DUMP.replace('enabled=0',''),DUMP.replace('versionCode=3','versionName=3'),DUMP.replace('User 0:','User 10:'),DUMP.replace('installed=true','installed=false'),DUMP.split('  Package [net.')[0]]:
            with self.subTest(text=text),self.assertRaises(Refused):parse_packages(LIST,text)
    def test_the_factory_copy_of_an_updated_app_is_not_a_second_state(self):
        hidden='Hidden system packages:\n  Package [org.example.promotions] (fff):\n    userId=10012\n    versionCode=1 minSdk=24\n    User 0: installed=true enabled=1\n'
        self.assertEqual(parse_packages(LIST,DUMP+hidden+'Shared users:\n  SharedUser [x] (1):\n'),parse_packages(LIST,DUMP))
    def test_duplicate_and_malformed_reports_refused(self):
        for listing,text in [(LIST,DUMP+DUMP),(LIST+'\ninvalid',DUMP),('',DUMP)]:
            with self.assertRaises(Refused):parse_packages(listing,text)

class WayBackTest(unittest.TestCase):
    """Would Android's Settings switch this app back on? Read from the installed package; Java runs the same cases."""
    def test_each_kind_of_app(self):
        for case in FIXTURE['way_back_cases']:
            with self.subTest(case['why']):
                app=case.get('package','org.example.app')
                state='    userId=10012\n    versionCode=3 minSdk=24\n    User 0: installed=true hidden=false enabled=0\n'
                dump='Packages:\n  Package [android] (a1):\n'+state+FIXTURE['way_back_platform']+f'  Package [{app}] (b2):\n'+state+case['dump']
                value=parse_packages('package:android\npackage:'+app,dump)
                if 'setup_package' in case:value['android']['setup_package']=case['setup_package']
                self.assertEqual(way_back(app,value[app],value['android']),case['way_back'])
                value=parse_packages('package:android\npackage:'+app,dump.replace(FIXTURE['way_back_platform'],''))
                self.assertEqual(way_back(app,value[app],value['android']),'unreadable','without the platform key nothing can be compared')

class CollectorTest(unittest.TestCase):
    def transport(self):
        class Fake:
            connections={'one':{'address':'192.168.1.9:33333','serial':'tv-1','firmware':'fixture/1'}}
            user='0'
            def identity(self,address):return dict(serial='tv-1',firmware='fixture/1',manufacturer='Example',model='Fixture',product='fixture',board='fixture')
            def command(self,*args):
                command=args[3:]
                if command==('am','get-current-user'):return self.user
                if command==('pm','list','packages','--user','0'):return LIST
                if command==('dumpsys','package'):return DUMP
                if command[0:3]==('cmd','package','resolve-activity'):return 'net.biohack.homeboard.debug/com.gathin.tvhome.MainActivity'
                if command[0:3]==('cmd','package','query-activities'):return 'net.biohack.homeboard.debug/com.gathin.tvhome.MainActivity'
                if command[0]=='ps':return 'UID NAME\n10012 org.example.promotions\n'
                raise AssertionError(command)
        return Fake()
    def test_complete_collection_retains_active_and_home_roles(self):
        from cleanup.inventory import Executor
        value=Executor(self.transport(),'one').inspect()
        self.assertEqual(value['device']['id'],'tv-1')
        self.assertIn('home',value['packages']['net.biohack.homeboard.debug']['roles'])
        self.assertIn('active process',value['packages']['org.example.promotions']['roles'])
        self.assertFalse(value['packages']['org.example.promotions']['dependencies_verified'])
    def test_other_user_and_changed_identity_refused(self):
        from cleanup.inventory import Executor
        transport=self.transport();transport.user='10'
        with self.assertRaises(Refused):Executor(transport,'one').inspect()
        transport=self.transport();transport.connections={'one':dict(transport.connections['one'],serial='other')}
        with self.assertRaises(Refused):Executor(transport,'one').inspect()

"""Compares every field the app sends with YouTube's own live field list. Usage: check_fields.py discovery.json"""
import json,sys
d=json.load(open(sys.argv[1])); S=d['schemas']
sent={'VideoSnippet':'title description tags categoryId defaultLanguage defaultAudioLanguage','VideoStatus':'privacyStatus publishAt selfDeclaredMadeForKids containsSyntheticMedia license embeddable publicStatsViewable','VideoPaidProductPlacementDetails':'hasPaidProductPlacement','VideoRecordingDetails':'recordingDate','Video':'snippet status paidProductPlacementDetails recordingDetails','PlaylistItemSnippet':'playlistId resourceId'}
bad=[(k,f) for k,v in sent.items() for f in v.split() if f not in S.get(k,{}).get('properties',{})]
ins=d['resources']['videos']['methods']['insert']
print('unknown fields:',bad or 'none'); print('address:',ins['mediaUpload']['protocols']['resumable']['path'],'| notifySubscribers option:', 'notifySubscribers' in ins['parameters'],'| max size:',ins['mediaUpload'].get('maxSize'))
print('visibility choices:',S['VideoStatus']['properties']['privacyStatus'].get('enum')); print('account permissions allowed:',ins['scopes'])
sys.exit(bool(bad))

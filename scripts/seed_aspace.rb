#!/usr/bin/env ruby
# Seeds the LOCAL ArchivesSpace (http://localhost:8089 by default) with the fictional
# "Professor Meera Rao papers" collection. Standard library only; safe to run twice.
# Fictional data only: no real people, institutions or records.
require 'net/http'
require 'json'
require 'uri'

API = ENV.fetch('ASPACE_LOCAL_API', 'http://localhost:8089')
abort "Refusing to talk to a non-local ArchivesSpace: #{API}" unless API =~ %r{\Ahttp://(localhost|127\.0\.0\.1)[:/]}

def http(method, path, body = nil, session = nil, form = nil)
  uri = URI(API + path)
  req = Net::HTTP.const_get(method.capitalize).new(uri)
  req['X-ArchivesSpace-Session'] = session if session
  if form
    req.set_form_data(form)
  elsif body
    req['Content-Type'] = 'application/json'
    req.body = JSON.generate(body)
  end
  res = Net::HTTP.start(uri.host, uri.port, read_timeout: 120) { |h| h.request(req) }
  parsed = (JSON.parse(res.body) rescue res.body)
  unless res.is_a?(Net::HTTPSuccess)
    abort "#{method} #{path} failed: HTTP #{res.code} #{parsed.inspect[0, 600]}"
  end
  parsed
end

user = ENV.fetch('ASPACE_ADMIN_USER', 'admin')
pass = ENV.fetch('ASPACE_ADMIN_PASSWORD', 'admin')
session = http('post', "/users/#{URI.encode_www_form_component(user)}/login", nil, nil, 'password' => pass)['session']

repo = http('get', '/repositories', nil, session).find { |r| r['repo_code'] == 'RAO' }
if repo
  repo_uri = repo['uri']
  puts "Repository already exists: #{repo_uri}"
else
  repo_uri = http('post', '/repositories', {
    'jsonmodel_type' => 'repository', 'repo_code' => 'RAO',
    'name' => 'Rao Demo Archives (fictional)', 'publish' => true
  }, session)['uri']
  puts "Created repository #{repo_uri}"
end

existing = http('get', "#{repo_uri}/resources?all_ids=true", nil, session)
found = existing.map { |id| http('get', "#{repo_uri}/resources/#{id}", nil, session) }.find { |r| r['id_0'] == 'RAO-001' }
if found
  puts "Resource already exists: #{found['uri']}"
  exit 0
end

agent = http('post', '/agents/people', {
  'jsonmodel_type' => 'agent_person', 'publish' => true,
  'names' => [{ 'jsonmodel_type' => 'name_person', 'primary_name' => 'Rao', 'rest_of_name' => 'Meera',
                'qualifier' => 'fictional', 'name_order' => 'inverted', 'sort_name_auto_generate' => true,
                'source' => 'local' }]
}, session)['uri']

subject = http('post', '/subjects', {
  'jsonmodel_type' => 'subject', 'source' => 'local', 'vocabulary' => '/vocabularies/1', 'publish' => true,
  'terms' => [{ 'jsonmodel_type' => 'term', 'term' => 'River ecology (fictional demo)', 'term_type' => 'topical',
                'vocabulary' => '/vocabularies/1' }]
}, session)['uri']

def date(expr, b, e)
  { 'jsonmodel_type' => 'date', 'date_type' => 'inclusive', 'label' => 'creation',
    'expression' => expr, 'begin' => b, 'end' => e }
end

def note(type, text)
  { 'jsonmodel_type' => 'note_multipart', 'type' => type, 'publish' => true,
    'subnotes' => [{ 'jsonmodel_type' => 'note_text', 'content' => text, 'publish' => true }] }
end

resource = http('post', "#{repo_uri}/resources", {
  'jsonmodel_type' => 'resource', 'title' => 'Professor Meera Rao papers (fictional)', 'id_0' => 'RAO-001',
  'level' => 'collection', 'publish' => true,
  'dates' => [date('1962-2003', '1962', '2003')],
  'extents' => [{ 'jsonmodel_type' => 'extent', 'portion' => 'whole', 'number' => '5', 'extent_type' => 'linear_feet' }],
  'lang_materials' => [{ 'jsonmodel_type' => 'lang_material',
                         'language_and_script' => { 'jsonmodel_type' => 'language_and_script', 'language' => 'eng' } }],
  'finding_aid_language' => 'eng', 'finding_aid_script' => 'Latn',
  'linked_agents' => [{ 'ref' => agent, 'role' => 'creator' }],
  'subjects' => [{ 'ref' => subject }],
  'notes' => [note('scopecontent', 'Fictional papers of Professor Meera Rao, a made-up river ecologist, created only for a software demonstration.')]
}, session)['uri']
puts "Created resource #{resource}"

boxes = [
  ['Box 1: Correspondence', '1970-1985', '1970', '1985'],
  ['Box 2: Correspondence', '1986-1999', '1986', '1999'],
  ['Box 3: Manuscripts and lecture notes', '1978-1984', '1978', '1984'],
  ['Box 4: Field work', '1962-1974', '1962', '1974'],
  ['Box 5: Photographs and events', '1979-2003', '1979', '2003']
]
box4_children = [
  ['Field notebooks', '1962-1968', '1962', '1968'],
  ['Narmada survey photographs', '1965', '1965', '1965'],
  ['Coastal wetlands photographs', '1974', '1974', '1974']
]
boxes.each_with_index do |(title, expr, b, e), i|
  ao = http('post', "#{repo_uri}/archival_objects", {
    'jsonmodel_type' => 'archival_object', 'title' => title, 'level' => 'file', 'publish' => true,
    'resource' => { 'ref' => resource }, 'position' => i, 'dates' => [date(expr, b, e)],
    'linked_agents' => [{ 'ref' => agent, 'role' => 'creator' }]
  }, session)['uri']
  puts "  #{ao}  #{title}"
  next unless title.start_with?('Box 4')
  box4_children.each_with_index do |(ct, cexpr, cb, ce), j|
    c = http('post', "#{repo_uri}/archival_objects", {
      'jsonmodel_type' => 'archival_object', 'title' => ct, 'level' => 'item', 'publish' => true,
      'resource' => { 'ref' => resource }, 'parent' => { 'ref' => ao }, 'position' => j,
      'dates' => [date(cexpr, cb, ce)], 'linked_agents' => [{ 'ref' => agent, 'role' => 'creator' }],
      'notes' => [note('scopecontent', "Fictional #{ct.downcase} from Professor Rao's made-up field work.")]
    }, session)['uri']
    puts "    #{c}  #{ct}"
  end
end
puts 'ArchivesSpace seed done.'

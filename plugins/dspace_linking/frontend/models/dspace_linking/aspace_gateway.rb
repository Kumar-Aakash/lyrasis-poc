require 'json'
require 'uri'

module DspaceLinking
  # ArchivesSpace side of LinkBatch, run inside the staff interface (frontend) with the
  # signed-in user's own backend session, so every write obeys that user's permissions.
  # ArchivesSpace has no PATCH: updates are GET -> merge -> POST of the full record.
  class AspaceGateway
    def get_record(uri)
      JSONModel::HTTP.get_json(uri)
    rescue StandardError => e
      raise AspaceNotFound, uri if e.class.name =~ /RecordNotFound/
      raise
    end

    def save_record(uri, record)
      post(uri, record)
    end

    # Repository-wide lookup by Identifier (digital_object_id). Spec: find-or-create.
    def find_digital_object(repo_id, identifier)
      json = JSONModel::HTTP.get_json("/repositories/#{repo_id}/find_by_id/digital_objects",
                                      'digital_object_id[]' => identifier)
      ref = Array(json && json['digital_objects']).first
      ref && ref['ref']
    end

    def create_digital_object(repo_id, record)
      body = post("/repositories/#{repo_id}/digital_objects", record)
      body['uri'] || "/repositories/#{repo_id}/digital_objects/#{body['id']}"
    end

    private

    def post(path, record)
      url = URI("#{JSONModel::HTTP.backend_url}#{path}")
      res = JSONModel::HTTP.post_json(url, JSON.generate(record))
      body = (JSON.parse(res.body) rescue {})
      return body if res.code.to_i >= 200 && res.code.to_i < 300
      raise AspaceNotFound, path if res.code.to_i == 404
      detail = body['error'] ? body['error'].to_json : "HTTP #{res.code}"
      raise AspaceWriteError, "#{path}: #{detail}"[0, 500]
    end
  end
end

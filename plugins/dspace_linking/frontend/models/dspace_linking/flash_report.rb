module DspaceLinking
  # Turns a LinkBatch report into the existing Rails flash keys the staff interface
  # already renders after a save (shared/_flash_messages): :info and :warning.
  # No new warning UI (spec A1-2 ES-06, "Error Reporting").
  module FlashReport
    def self.messages(report, t)
      out = {}
      return out if report.nil?
      if report['aborted']
        out[:warning] = t.call('plugins.dspace_linking.messages.aborted', reason: report['aborted'])
        return out
      end
      return out if report['total'].to_i.zero?
      warnings = report['results'].flat_map { |r| r['warnings'] + r['errors'] }.uniq
      created = report['results'].select { |r| r['do_was_created'] }.map { |r| r['digital_object_ref'] }.uniq.length
      out[:info] = t.call('plugins.dspace_linking.messages.summary',
                          succeeded: report['succeeded'], total: report['total'], created: created)
      out[:warning] = warnings.join(' ') unless warnings.empty?
      out
    end
  end
end
